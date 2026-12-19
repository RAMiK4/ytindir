package com.deniscerri.ytdl

import android.app.Application
import android.content.Intent
import android.content.Context
import android.os.Build
import android.os.Looper
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceManager
import com.deniscerri.ytdl.core.RuntimeManager
import com.deniscerri.ytdl.core.models.ExecuteException
import com.deniscerri.ytdl.database.DBManager
import com.deniscerri.ytdl.database.repository.ObserveSourcesRepository
import com.deniscerri.ytdl.services.BgUtilsPoTokenGeneratorService
import com.deniscerri.ytdl.util.NameTemplates
import com.deniscerri.ytdl.util.ApkInstallUtil
import com.deniscerri.ytdl.util.BgUtilsPoTokenGeneratorUtil
import com.deniscerri.ytdl.util.Extensions.hasReachedEnd
import com.deniscerri.ytdl.util.NotificationUtil
import com.deniscerri.ytdl.util.ObserveAlarmScheduler
import com.deniscerri.ytdl.util.ThemeUtil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


class App : Application() {

    /**
     * YTindir: the share menu's "Quick download" entry downloaded the last used choice in the background,
     * with nothing telling what it would be: turned off for those who had it on.
     */
    private fun disableQuickDownloadShare() {
        runCatching {
            val alias = android.content.ComponentName(this, "com.deniscerri.ytdl.quickDownloadShareAlias")
            if (packageManager.getComponentEnabledSetting(alias) == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                packageManager.setComponentEnabledSetting(alias,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
            }
            PreferenceManager.getDefaultSharedPreferences(this).edit().putBoolean("show_quick_download_share", false).apply()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        val sharedPreferences =  PreferenceManager.getDefaultSharedPreferences(this@App)
        setDefaultValues()
        disableQuickDownloadShare()
        // YTindir: the format list's filter and its NewPipe format source are gone: back to every format, from yt-dlp
        PreferenceManager.getDefaultSharedPreferences(this).let { sp ->
            if (!sp.getBoolean("format_filter_reset", false)) {
                sp.edit().putString("format_filter", "ALL").putString("formats_source", "yt-dlp")
                    .putBoolean("format_filter_reset", true).apply()
            }
        }
        // YTindir: SponsorBlock was a hidden setting stored as on; it comes back off, for the user to turn on
        PreferenceManager.getDefaultSharedPreferences(this).let { sp ->
            if (!sp.getBoolean("sponsorblock_reset", false)) {
                sp.edit().putBoolean("use_sponsorblock", false).putBoolean("sponsorblock_reset", true).apply()
            }
        }
        // YTindir: the preferred format sizes and the format list's order are hidden settings now: back to their
        // defaults once, so a value set before doesn't keep changing which format is picked or how the list is sorted
        PreferenceManager.getDefaultSharedPreferences(this).let { sp ->
            if (!sp.getBoolean("format_size_order_reset", false)) {
                sp.edit().putString("preferred_format_size", "").putString("preferred_format_size_audio", "")
                    .putString("format_order", "filesize").putBoolean("format_size_order_reset", true).apply()
            }
        }
        ThemeUtil.init(this)
        // YTindir: the app's light/dark mode before the first screen is attached (see ThemeUtil.applyNightModeSetting)
        ThemeUtil.applyNightModeSetting(this)

        val processName = getProcessNameImpl()
        if (processName.endsWith(":incognito_process") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            webViewDataSuffix = "incognito_store"
            WebView.setDataDirectorySuffix("incognito_store")
            return
        }
        // YTindir: the cookies browser runs in a process of its own, so its WebView can't put the
        // app's screens on the system's light/dark mode (it reset the resources' configuration)
        if (processName.endsWith(":cookies_process")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                webViewDataSuffix = "cookies_store"
                WebView.setDataDirectorySuffix("cookies_store")
            }
            return
        }

        applicationScope = CoroutineScope(SupervisorJob())
        applicationScope.launch((Dispatchers.IO)) {
            try {
                createNotificationChannels()
                initLibraries()

                val appVer = sharedPreferences.getString("version", "")!!
                if(appVer.isEmpty() || appVer != BuildConfig.VERSION_NAME){
                    sharedPreferences.edit(commit = true){
                        putString("version", BuildConfig.VERSION_NAME)
                    }
                }

                val db = DBManager.getInstance(this@App)
                val scheduler = ObserveAlarmScheduler(this@App)
                db.observeSourcesDao.getAllSources()
                    .filter { it.status == ObserveSourcesRepository.SourceStatus.ACTIVE && !it.hasReachedEnd() }
                    .forEach { scheduler.schedule(it) }         // idempotent: FLAG_UPDATE_CURRENT updates in place

            }catch (e: Exception){
                Looper.prepare().runCatching {
                    Toast.makeText(this@App, e.message, Toast.LENGTH_SHORT).show()
                }
                e.printStackTrace()
            }
        }
    }
    @Throws(ExecuteException::class)
    private fun initLibraries() {
        RuntimeManager.getInstance().init(this)
    }

    private fun setDefaultValues(){
        val SPL = 1
        val sp = PreferenceManager.getDefaultSharedPreferences(this)
        if (sp.getInt("spl", 0) != SPL) {
            applyDefaults(this)
            sp.edit().putInt("spl", SPL).apply()
        }

        // YTindir: the title alone is the default file name now: the old "Channel - Title" default
        // (never changed by the user) becomes it, once
        if (!sp.getBoolean("title_name_default_v1", false)) {
            sp.edit().apply {
                listOf("file_name_template", "file_name_template_audio").forEach { key ->
                    if (sp.getString(key, null) == NameTemplates.OLD_DEFAULT) putString(key, NameTemplates.DEFAULT)
                }
                putBoolean("title_name_default_v1", true)
            }.apply()
        }

        // YTindir: the labelled navigation bar is the default look again; the minimal one is a choice in
        // Settings → General (test builds switched everyone to the minimal one once, it is not undone)

        // YTindir: the cover goes into the file by default, for audio and video (the download card's Cover
        // button is on): turned on once for everyone
        if (!sp.getBoolean("cover_default_v1", false)) {
            sp.edit()
                .putBoolean("embed_thumbnail", true)
                .putBoolean("video_embed_thumbnail", true)
                .putBoolean("cover_default_v1", true)
                .apply()
        }

        // YTindir: the Modern look is the default: the old default (the YTindir tone, now Classic) becomes
        // Modern once; Classic stays a choice
        if (!sp.getBoolean("modern_theme_v1", false)) {
            sp.edit().apply {
                if (sp.getString("theme_accent", "ytindr") == "ytindr") putString("theme_accent", "modern")
                putBoolean("modern_theme_v1", true)
            }.apply()
        }

        // YTindir: ALAC and Vorbis are no longer audio format choices: a saved one becomes MP3, once
        if (!sp.getBoolean("audio_format_trim_v1", false)) {
            sp.edit().apply {
                if (sp.getString("audio_format", "") in listOf("alac", "vorbis")) putString("audio_format", "mp3")
                putBoolean("audio_format_trim_v1", true)
            }.apply()
        }

    }

    private fun createNotificationChannels() {
        val notificationUtil = NotificationUtil(this)
        notificationUtil.createNotificationChannel()
    }

    private fun getProcessNameImpl() : String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            packageName
        }
    }

    companion object {
        private const val TAG = "App"
        private lateinit var applicationScope: CoroutineScope
        lateinit var instance: App
        /** The WebView data directory suffix of this process, null for the default one. */
        var webViewDataSuffix: String? = null

        /** YTindir: the settings of a new install: the defaults of every settings screen, then our own */
        fun applyDefaults(context: Context) {
            val sp = PreferenceManager.getDefaultSharedPreferences(context)
            PreferenceManager.setDefaultValues(context, R.xml.root_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.downloading_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.general_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.processing_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.folders_preference, true)
            PreferenceManager.setDefaultValues(context, R.xml.updating_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.ytdlp_update_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.app_update_preferences, true)
            PreferenceManager.setDefaultValues(context, R.xml.advanced_preferences, true)
            // YTindir: recommended defaults for new installs (existing settings are never touched)
            sp.edit()
                .putString("ytdlnis_theme", "Dark")
                .putString("audio_format", "mp3")
                .putString("audio_codec", "opus")
                .putString("audio_bitrate", "192k")
                .putString("video_format", "mp4")
                .putString("video_codec", "avc|h264")
                .putString("video_quality", "1080p_ytdlnisgeneric")
                .putString("file_name_template", "%(title)s")
                .putString("file_name_template_audio", "%(title)s")
                .putString("navigation_bar", "0,3,1,2")
                .putString("ytdlp_source", "nightly")
                .putBoolean("use_cookies", true)
                .putBoolean("embed_metadata", true)
                .putBoolean("embed_thumbnail", true)
                .putBoolean("crop_thumbnail", false)
                .putBoolean("metered_networks", true)
                .putBoolean("check_clipboard_home", true)
                .putBoolean("automatic_backup", true)
                .putBoolean("auto_update_ytdlp", true)
                .putBoolean("update_app", true)
                .putBoolean("ytindir_media_defaults_v1", true)
                .apply()
        }

        /**
         * YTindir: Settings → Backup and restore → Restore default settings. Every setting goes back to
         * what a new install has; folders, versions of the downloaded tools, the user's own name
         * templates and yt-dlp sources, and one-time steps already done are kept
         */
        fun resetToDefaults(context: Context) {
            val sp = PreferenceManager.getDefaultSharedPreferences(context)
            val keepKeys = setOf(
                "music_path", "video_path", "image_path", "command_path", "cache_path", "backup_path",
                "version", "ytdl-version", "dlpVersionName", "galleryDlVersion", "gallery_dl_last_update_check",
                "welcome_completed", "spl", "filename_templates", "custom_ytdlp_sources",
                "skip_reminding_package_update", "skip_updates", "instagram_stale_session"
            )
            val kept = sp.all.filterKeys { key ->
                key in keepKeys || key.endsWith("_v1") || key.endsWith("_ver") || key.endsWith("_migrated") || key.endsWith("_reset")
            }
            sp.edit().apply {
                clear()
                kept.forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST")
                    when (value) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is Set<*> -> putStringSet(key, value as Set<String>)
                    }
                }
            }.commit()
            applyDefaults(context)
        }
    }
}