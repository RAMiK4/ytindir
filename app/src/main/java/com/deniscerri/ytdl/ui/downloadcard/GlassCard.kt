package com.deniscerri.ytdl.ui.downloadcard

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.database.models.DownloadItem
import com.deniscerri.ytdl.database.models.Format
import com.deniscerri.ytdl.util.FileUtil
import com.deniscerri.ytdl.util.QuickFormats
import java.io.File

/**
 * YTindir: the parts of the glass download card the audio and video tabs share: the quality capsules,
 * the line with the chosen format, the round option buttons and the folder line.
 */
object GlassCard {

    /** A capsule of the quality row: "1080p" over "412 MB" */
    data class Capsule(val label: String, val sub: String?, val selected: Boolean, val onClick: () -> Unit)

    fun renderCapsules(scroll: HorizontalScrollView, row: LinearLayout, capsules: List<Capsule>) {
        row.removeAllViews()
        val inflater = LayoutInflater.from(row.context)
        var selectedView: View? = null
        capsules.forEach { capsule ->
            val view = inflater.inflate(R.layout.download_quality_capsule, row, false)
            view.findViewById<TextView>(R.id.capsule_label).text = capsule.label
            view.findViewById<TextView>(R.id.capsule_size).apply {
                text = capsule.sub
                isVisible = !capsule.sub.isNullOrBlank()
            }
            view.isSelected = capsule.selected
            view.clipToOutline = true
            view.contentDescription = listOfNotNull(capsule.label, capsule.sub).joinToString(", ")
            view.setOnClickListener { capsule.onClick() }
            row.addView(view)
            if (capsule.selected) selectedView = view
        }
        row.isVisible = capsules.isNotEmpty()
        // the chosen capsule in sight (in the middle) when the row is wider than the screen
        selectedView?.let { chosen ->
            chosen.doOnLayout {
                val start = row.left + chosen.left - scroll.scrollX
                if (start < 0 || start + chosen.width > scroll.width) {
                    scroll.smoothScrollTo(maxOf(0, row.left + chosen.left + chosen.width / 2 - scroll.width / 2), 0)
                }
            }
        }
    }

    /** "4K", "2K", "1080p"... for a video height */
    fun qualityLabel(height: Int): String = when {
        height >= 4320 -> "8K"
        height >= 2160 -> "4K"
        height >= 1440 -> "2K"
        else -> "${height}p"
    }

    /** what a capsule says under a quality whose size is not known: the other name of the quality */
    fun qualityHint(height: Int): String = when {
        height >= 1440 -> "${height}p"
        height >= 1080 -> "FHD"
        height >= 720 -> "HD"
        else -> "SD"
    }

    fun sizeLabel(bytes: Long, approx: Boolean = false): String? {
        if (bytes <= 10L) return null
        val readable = FileUtil.convertFileSize(bytes)
        if (readable == "?") return null
        return if (approx) "~$readable" else readable
    }

    /** a codec as people know it: "Opus", "AAC", "H.264", "VP9"... */
    private fun audioCodecName(acodec: String): String? {
        val c = acodec.lowercase()
        return when {
            c.isBlank() || c == "none" -> null
            c.startsWith("opus") -> "Opus"
            c.startsWith("mp4a") || c.startsWith("aac") -> "AAC"
            c.startsWith("mp3") -> "MP3"
            c.startsWith("vorbis") -> "Vorbis"
            c.startsWith("flac") -> "FLAC"
            c.startsWith("ac-3") || c.startsWith("ac3") -> "AC-3"
            c.startsWith("ec-3") || c.startsWith("eac3") -> "E-AC-3"
            else -> acodec.substringBefore(".").uppercase()
        }
    }

    private fun isVideo(format: Format) = format.vcodec.isNotBlank() && format.vcodec != "none"

    /** a placeholder ("best", "1080p" before the formats were read): its codec fields hold settings, not codecs */
    private fun isGeneric(format: Format) = format.format_id.contains("ytdlnisgeneric") ||
        format.format_id in listOf("best", "worst", "ba", "wa", "bv", "") || QuickFormats.isQuickAudio(format)

    private fun noteLabel(context: Context, note: String): String? = when (note) {
        "", "Default" -> null
        "best" -> context.getString(R.string.best_quality)
        "worst" -> context.getString(R.string.worst_quality)
        else -> note
    }

    private fun containerLabel(context: Context, item: DownloadItem): String? =
        item.container.ifBlank { item.format.container }
            .takeUnless { it.isBlank() || it.equals("Default", true) || it == context.getString(R.string.defaultValue) }
            ?.uppercase()

    /** The video tab's line: "MP4 · H.264 60 fps · Opus audio" */
    fun videoFormatParts(context: Context, item: DownloadItem, audioFormats: List<Format>): List<String> {
        val format = item.format
        val parts = mutableListOf<String>()
        containerLabel(context, item)?.let { parts.add(it) }
        when {
            QuickFormats.isQuickVideo(format) -> parts.add(QuickFormats.codecLabel(format))
            isGeneric(format) -> noteLabel(context, format.format_note)
                ?.takeIf { QuickFormats.heightOf(format) == null }?.let { parts.add(it) }
            isVideo(format) -> listOfNotNull(QuickFormats.codecLabel(format).takeIf { it.isNotBlank() }, QuickFormats.fpsLabel(format))
                .joinToString(" ").takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }
        val audioCodec = when {
            item.videoPreferences.removeAudio -> null
            audioFormats.isNotEmpty() -> audioCodecName(audioFormats.first().acodec)
            !isGeneric(format) && isVideo(format) -> audioCodecName(format.acodec)
            else -> null
        }
        if (item.videoPreferences.removeAudio) parts.add(context.getString(R.string.download_card_no_audio))
        else audioCodec?.let { parts.add(context.getString(R.string.download_card_audio_codec, it)) }
        return parts
    }

    /** The audio tab's line: "OPUS · Opus 160 kbps" */
    fun audioFormatParts(context: Context, item: DownloadItem): List<String> {
        val format = item.format
        val parts = mutableListOf<String>()
        containerLabel(context, item)?.let { parts.add(it) }
        val bitrate = item.audioPreferences.bitrate.takeIf { it.isNotBlank() }
        when {
            format.format_id == QuickFormats.AUDIO_MP3 ->
                parts.add("${QuickFormats.MP3_SOURCE_LABEL} ${bitrate ?: "${QuickFormats.MP3_KBPS} kbps"}")
            isGeneric(format) -> listOfNotNull(noteLabel(context, format.format_note), bitrate).joinToString(" ")
                .takeIf { it.isNotBlank() }?.let { parts.add(it) }
            else -> listOfNotNull(audioCodecName(format.acodec), bitrate ?: QuickFormats.kbpsLabel(format)).joinToString(" ")
                .takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }
        // "M4A · M4A": once
        return parts.distinctBy { it.lowercase() }
    }

    /** the parts, then "All formats ›" in the text's own colour, bold */
    fun formatLine(context: Context, parts: List<String>): CharSequence {
        val text = SpannableStringBuilder(parts.joinToString(" · "))
        if (text.isNotEmpty()) text.append("  ·  ")
        val start = text.length
        text.append(context.getString(R.string.quick_all_formats)).append(" ›")
        text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(ForegroundColorSpan(ContextCompat.getColor(context, R.color.glass_text)), start, text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    /** "Download/YTindir · 48.2 GB free" */
    fun folderLine(context: Context, downloadPath: String): String {
        val path = FileUtil.formatPath(downloadPath)
        val shown = path.removePrefix("/storage/emulated/0/").removePrefix("/storage/emulated/0").ifBlank { path }
        val free = FileUtil.convertFileSize(File(path).freeSpace)
        return if (free == "?" || free.isBlank()) shown
            else "$shown · " + context.getString(R.string.download_card_free_space, free)
    }

    /** a round option button: its icon, its name and what it opens */
    fun setupToggle(toggle: View, @DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
        toggle.findViewById<ImageView>(R.id.toggle_icon).setImageResource(icon)
        toggle.findViewById<TextView>(R.id.toggle_label).setText(label)
        toggle.contentDescription = toggle.context.getString(label)
        toggle.setOnClickListener { onClick() }
    }

    /** green when the option is on */
    fun setToggleOn(toggle: View, on: Boolean) {
        toggle.isActivated = on
    }

    /** a round button opens what its chip opens (performClick() doesn't check that the chip is enabled) */
    fun clickChip(page: View, chipId: Int) {
        page.findViewById<View>(chipId)?.takeIf { it.isEnabled }?.performClick()
    }

    /**
     * A round button as its chip is: hidden with it, faded when the chip is disabled or faded (Cut without
     * the video's length), green when its option is on
     */
    fun mirrorChip(page: View, toggleId: Int, chipId: Int, on: Boolean) {
        val toggle = page.findViewById<View>(toggleId) ?: return
        val chip = page.findViewById<View>(chipId)
        toggle.isVisible = chip == null || chip.isVisible
        val usable = chip == null || (chip.isEnabled && chip.alpha >= 1f)
        toggle.alpha = if (usable) 1f else 0.4f
        toggle.isActivated = on && chip?.isEnabled != false
    }

    /** the "More" options open or closed, and the More button green while they are open */
    fun showMore(page: View, open: Boolean, animate: Boolean) {
        val more = page.findViewById<View>(R.id.more_section) ?: return
        if (more.isVisible == open) {
            page.findViewById<View>(R.id.toggle_more)?.isActivated = open
            return
        }
        if (animate) (more.parent as? ViewGroup)?.let { TransitionManager.beginDelayedTransition(it, AutoTransition().setDuration(180)) }
        more.isVisible = open
        page.findViewById<View>(R.id.toggle_more)?.isActivated = open
    }
}
