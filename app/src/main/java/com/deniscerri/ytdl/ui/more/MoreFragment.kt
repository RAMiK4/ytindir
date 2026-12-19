package com.deniscerri.ytdl.ui.more

import android.content.Intent
import android.graphics.drawable.LayerDrawable
import androidx.core.content.ContextCompat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.core.view.children
import androidx.core.widget.TextViewCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import com.deniscerri.ytdl.MainActivity
import com.deniscerri.ytdl.BuildConfig
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.database.viewmodel.DownloadViewModel
import com.deniscerri.ytdl.ui.more.settings.SettingsActivity
import com.deniscerri.ytdl.ui.more.terminal.TerminalActivity
import com.deniscerri.ytdl.util.NavbarUtil
import com.deniscerri.ytdl.util.ThemeUtil
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlin.system.exitProcess

class MoreFragment : Fragment() {
    private lateinit var mainSharedPreferences: SharedPreferences
    private lateinit var mainSharedPreferencesEditor: SharedPreferences.Editor
    private lateinit var terminal: TextView
    private lateinit var logs: TextView
    private lateinit var commandTemplates: TextView
    private lateinit var downloadQueue: TextView
    private lateinit var downloads: TextView
    private lateinit var cookies: TextView
    private lateinit var observeSources: TextView
    private lateinit var terminateApp: TextView
    private lateinit var settings: TextView
    private lateinit var mainActivity: MainActivity
    private lateinit var downloadViewModel: DownloadViewModel
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        mainActivity = activity as MainActivity
        downloadViewModel = ViewModelProvider(this)[DownloadViewModel::class.java]
        return inflater.inflate(R.layout.fragment_more, container, false)
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mainSharedPreferences =  PreferenceManager.getDefaultSharedPreferences(requireContext())
        mainSharedPreferencesEditor = mainSharedPreferences.edit()
        terminal = view.findViewById(R.id.terminal)
        logs = view.findViewById(R.id.logs)
        commandTemplates = view.findViewById(R.id.command_templates)
        downloads = view.findViewById(R.id.downloads)
        downloadQueue = view.findViewById(R.id.download_queue)
        cookies = view.findViewById(R.id.cookies)
        observeSources = view.findViewById(R.id.observe_sources)
        terminateApp = view.findViewById(R.id.terminate)
        settings = view.findViewById(R.id.settings)

        val title = view.findViewById<TextView>(R.id.app_title)
        title.text = ThemeUtil.getStyledAppName(requireContext(), withMark = false)
        view.findViewById<TextView>(R.id.app_version).text = "v${BuildConfig.VERSION_NAME}"
        fitLogoToIcon(view, title)
        if (ThemeUtil.isModern(requireContext())) styleModernRows(view)

        var showingTerminal = false
        var showingDownloads = false
        var showingDownloadQueue = false

        NavbarUtil.getNavBarItems(requireContext()).apply {
            showingTerminal = any { n -> n.itemId == R.id.terminalActivity && n.isVisible }
            showingDownloads = any { n -> n.itemId == R.id.historyFragment && n.isVisible }
            showingDownloadQueue = any { n -> n.itemId == R.id.downloadQueueMainFragment && n.isVisible }
        }

        terminal.isVisible = !showingTerminal
        downloads.isVisible = !showingDownloads
        downloadQueue.isVisible = !showingDownloadQueue
        view.findViewById<View>(R.id.more_divider_1).isVisible = downloads.isVisible && downloadQueue.isVisible
        view.findViewById<View>(R.id.more_divider_2).isVisible = downloads.isVisible || downloadQueue.isVisible

        // YTindir: the terminal is back (unless it's in the navigation bar); these stay hidden
        view.findViewById<View>(R.id.more_divider_terminal).isVisible = terminal.isVisible
        commandTemplates.isVisible = false
        observeSources.isVisible = false

        terminal.setOnClickListener {
            val intent = Intent(context, TerminalActivity::class.java)
            startActivity(intent)
        }

        logs.setOnClickListener {
            findNavController().navigate(R.id.downloadLogListFragment)
        }

        commandTemplates.setOnClickListener {
            findNavController().navigate(R.id.commandTemplatesFragment)
        }

        downloads.setOnClickListener {
            findNavController().navigate(R.id.historyFragment)
        }

        downloadQueue.setOnClickListener {
            findNavController().navigate(R.id.downloadQueueMainFragment)
        }

        cookies.setOnClickListener {
            findNavController().navigate(R.id.cookiesFragment)
        }

        observeSources.setOnClickListener {
            findNavController().navigate(R.id.observeSourcesFragment)
        }

        terminateApp.setOnClickListener {
            showTerminateConfirmationDialog()
        }
        terminateApp.setOnLongClickListener {
            showTerminateConfirmationDialog(skipPreference = true)
            true
        }

        settings.setOnClickListener {
            val intent = Intent(context, SettingsActivity::class.java)
            startActivity(intent)
        }

    }

    /**
     * YTindir: the logo and the version under it stay within the icon's height: the logo's capitals a little
     * over half of it (never larger than the home screen's logo), starting level with the icon's top, and the
     * version's figures ending level with its bottom. The empty room of the logo's line (above the capitals, under the baseline, and its glow's room on
     * each side in the dark theme) is taken back with negative margins; nothing around it cuts the glow.
     */
    private fun fitLogoToIcon(root: View, title: TextView) {
        val context = requireContext()
        val density = resources.displayMetrics.density
        val icon = root.findViewById<View>(R.id.app_icon)
        val column = root.findViewById<ViewGroup>(R.id.app_title_column)
        val version = root.findViewById<TextView>(R.id.app_version)
        (column.parent as? ViewGroup)?.apply { clipChildren = false; clipToPadding = false }
        column.clipChildren = false
        column.clipToPadding = false

        val iconHeight = icon.layoutParams.height
        val inset = (2 * density).toInt()
        val minGap = (6 * density).toInt()
        val regular = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.oswald_regular) }.getOrNull()
        val versionCap = com.deniscerri.ytdl.util.LogoSpan.capHeight(regular, version.textSize).toInt()
        val probe = com.deniscerri.ytdl.util.LogoSpan.capHeight(ThemeUtil.getDisplayTypeface(context), 100f)
        // never larger than the logo on the home screen (its toolbar title, 30sp)
        val homeSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 30f, resources.displayMetrics)
        val homeCap = (probe * homeSize / 100f).toInt()
        // the capitals a little over half the icon, less if a large font leaves the version no room
        val cap = minOf((iconHeight * 0.56f).toInt(), iconHeight - 2 * inset - minGap - versionCap, homeCap)
            .coerceAtLeast((16 * density).toInt())
        // the text size whose capitals are [cap] high
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 100f * cap / probe)
        title.text = ThemeUtil.getStyledAppName(context, withMark = false)

        title.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        version.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val above = title.baseline - cap
        val below = title.measuredHeight - title.baseline
        val glowPad = ThemeUtil.logoGlowPad(context, title.textSize)
        (column.layoutParams as ViewGroup.MarginLayoutParams).marginStart = (16 * density).toInt()
        (title.layoutParams as ViewGroup.MarginLayoutParams).apply {
            topMargin = inset - above
            marginStart = -glowPad
        }
        // the version's baseline on the icon's bottom edge (less the inset)
        val versionTop = iconHeight - inset - version.baseline
        (version.layoutParams as ViewGroup.MarginLayoutParams).topMargin = versionTop - (inset + cap + below)
        // the column is as tall as the icon; its children are placed from its top
        column.layoutParams.height = iconHeight
    }

    /**
     * YTindir Modern: the rows like the settings rows: each icon in a round glass circle and the text in the
     * glass colours, on cards raised off the background (the 12% grey, white in the light theme) with a
     * fine glass edge, split by lines of the background's own colour.
     */
    private fun styleModernRows(root: View) {
        val context = requireContext()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val background = MaterialColors.getColor(root, android.R.attr.colorBackground)
        val text = ContextCompat.getColor(context, R.color.glass_text)
        val error = MaterialColors.getColor(root, androidx.appcompat.R.attr.colorError)

        listOf(downloads, downloadQueue, cookies, logs, terminal, settings, terminateApp).forEach { row ->
            val icon = row.compoundDrawablesRelative[0]?.mutate() ?: return@forEach
            val tint = if (row === terminateApp) error else text
            // a colour filter: the TextView clears the tint of its drawables (and their layers') itself
            icon.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            val circle = ContextCompat.getDrawable(context, R.drawable.bg_glass_circle)!!.mutate()
            val layers = LayerDrawable(arrayOf(circle, icon)).apply {
                setLayerInset(1, dp(9), dp(9), dp(9), dp(9))
            }
            layers.setBounds(0, 0, dp(40), dp(40))
            TextViewCompat.setCompoundDrawableTintList(row, null)
            row.setCompoundDrawablesRelative(layers, null, null, null)
            row.compoundDrawablePadding = dp(16)
            row.minHeight = dp(64)
            row.setPaddingRelative(dp(16), dp(8), dp(16), dp(8))
            row.setTextColor(if (row === terminateApp) error else text)
        }

        fun style(group: ViewGroup) {
            (group.parent as? MaterialCardView)?.apply {
                setCardBackgroundColor(ContextCompat.getColor(context, R.color.ytindir_card_raised))
                strokeColor = ContextCompat.getColor(context, R.color.glass_stroke)
                strokeWidth = dp(1)
            }
            group.children.filter { it !is TextView }.forEach { divider ->
                divider.setBackgroundColor(background)
                divider.alpha = 1f
                (divider.layoutParams as ViewGroup.MarginLayoutParams).marginStart = dp(16 + 40 + 16)
            }
        }
        style(downloads.parent as ViewGroup)
        style(settings.parent as ViewGroup)
    }

    fun showTerminateConfirmationDialog(skipPreference: Boolean = false) {
        val shouldAskToTerminate = mainSharedPreferences.getBoolean("ask_terminate_app", true)
        if (!shouldAskToTerminate && !skipPreference) {
            terminateApp.isEnabled = false
            terminateApp()
            return
        }

        var doNotShowAgainFinalState = !shouldAskToTerminate

        lateinit var dialog: AlertDialog
        val terminateDialog = MaterialAlertDialogBuilder(requireContext())
        terminateDialog.setTitle(getString(R.string.kill_app))
        val dialogView = layoutInflater.inflate(R.layout.dialog_terminate_app, null)
        val checkbox = dialogView.findViewById<CheckBox>(R.id.doNotShowAgain)
        terminateDialog.setView(dialogView)

        checkbox.isChecked = doNotShowAgainFinalState
        checkbox.setOnCheckedChangeListener { _, isChecked ->
            doNotShowAgainFinalState = isChecked
        }

        terminateDialog.setNegativeButton(getString(R.string.cancel)) { dialogInterface, _ ->
            dialogInterface.cancel()
        }

        terminateDialog.setPositiveButton(getString(R.string.ok), null)
        dialog = terminateDialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            dialog.setCanceledOnTouchOutside(false)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
            mainSharedPreferencesEditor.putBoolean("ask_terminate_app", !doNotShowAgainFinalState).commit()
            terminateApp()
        }
    }

    fun terminateApp() {
        lifecycleScope.launch {
            downloadViewModel.pauseAllDownloads()
            mainActivity.finishAndRemoveTask()
            mainActivity.finishAffinity()
            exitProcess(0)
        }
    }

    companion object {
        const val TAG = "MoreFragment"
    }

}