package com.deniscerri.ytdl.ui.downloadcard

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.View
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.PlayerView
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.ui.BaseActivity
import com.deniscerri.ytdl.util.PreviewPlayer

/**
 * YTindir: the result card's player in full screen, as a screen of its own that really turns: a wide
 * video turns the screen sideways (with the sensor, either way), so the back gesture, the home bar and
 * the settings follow the turned screen. The card's screen isn't rebuilt: this one handles its own
 * turning, and the card takes the same player back when this closes.
 */
class FullscreenPlayerActivity : BaseActivity() {

    private lateinit var playerView: PlayerView
    private var orientationListener: OrientationEventListener? = null
    private var sawSideways = false
    private var pendingUpright = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val player = PreviewPlayer.player
        if (player == null) {
            finish()
            return
        }
        val wide = intent.getBooleanExtra(EXTRA_WIDE, true)
        requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        setContentView(R.layout.ytindir_player_fullscreen)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.navigationBarColor = android.graphics.Color.BLACK
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()

        playerView = findViewById(R.id.fullscreen_video_view)
        playerView.player = player
        playerView.findViewById<View>(R.id.exo_settings)?.setOnClickListener {
            PreviewPlayer.showSettings(playerView, player)
        }
        playerView.setFullscreenButtonClickListener { full ->
            if (!full) finish()
        }
        playerView.setFullscreenButtonState(true)

        // a wide video: turned back upright after it was held sideways, the card again (as in YouTube)
        if (wide) {
            orientationListener = object : OrientationEventListener(this) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val upright = orientation in 0..25 || orientation in 335..359
                    val sideways = orientation in 60..120 || orientation in 240..300
                    if (sideways) {
                        sawSideways = true
                        pendingUpright = 0L
                    } else if (upright && sawSideways && autoRotateOn()) {
                        val now = System.currentTimeMillis()
                        if (pendingUpright == 0L) pendingUpright = now
                        else if (now - pendingUpright > 400 && !isFinishing) finish()
                    } else {
                        pendingUpright = 0L
                    }
                }
            }.also { if (it.canDetectOrientation()) it.enable() }
        }
    }

    private fun autoRotateOn(): Boolean = runCatching {
        Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    }.getOrDefault(false)

    private fun hideBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    override fun onPause() {
        super.onPause()
        // the card takes the player back as soon as it shows again
        if (isFinishing) release()
    }

    override fun finish() {
        release()
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun release() {
        orientationListener?.disable()
        orientationListener = null
        if (::playerView.isInitialized) playerView.player = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_WIDE = "wide"
    }
}
