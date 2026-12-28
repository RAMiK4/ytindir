package com.deniscerri.ytdl.work

import com.deniscerri.ytdl.util.Extensions.tryConvertToTimestamp

/**
 * YTindir: what a download's card and notification show for each line of its output. ffmpeg only prints how much
 * it has written, so its stats are turned into "00:00:45 / 00:01:30 · 1.2MiB · 1.8x", and with
 * several cuts "Cut 2/5" goes first and the progress is the one of all the cuts together.
 *
 * @param cuts how many cuts the download has, 0 when it is a whole video
 */
class CutProgress(
    private val cuts: Int,
    private val preparing: String,
    private val cutLabel: (number: Int, total: Int) -> String
) {
    class Update(val text: String, val progress: Int)

    private var cut = 0
    private var cutMs = 0L
    private var progress = 0

    /** What to show for [line], null when it says nothing new. [lineProgress] is used outside of cuts */
    fun read(line: String, lineProgress: Int): Update? {
        // from the SectionDownload plugin, before each cut
        cutRegex.find(line)?.let {
            // the same cuts again, for a second format
            cut = (it.groupValues[1].toInt() - 1) % cuts.coerceAtLeast(1) + 1
            cutMs = (it.groupValues[2].toDouble() * 1000).toLong()
            progress = overall(0)
            return Update(withLabel(preparing), progress)
        }

        val isStats = line.contains("frame=") || line.trimStart().startsWith("size=")
        // ffmpeg rewrites its stats line with "\r", so one line can hold many updates: the last counts
        val stats = if (isStats) statsRegex.findAll(line).lastOrNull() else null
        if (stats == null) {
            if (cut == 0) return Update(line, lineProgress)
            // ffmpeg describes its files in many lines; the other steps ([ExtractAudio]...) are shown
            return if (stepRegex.containsMatchIn(line)) Update(withLabel(line), progress) else null
        }

        val (size, time, speed) = stats.destructured
        val timeMs = time.tryConvertToTimestamp() ?: return null
        if (cut > 0 && cutMs > 0) progress = overall((timeMs * 100 / cutMs).toInt().coerceIn(0, 100))
        val shown = if (cut > 0) progress else lineProgress
        // nothing written yet: ffmpeg is still reading its way to the start of the cut
        if (timeMs == 0L && size.trimStart('0').firstOrNull()?.isDigit() != true) return Update(withLabel(preparing), shown)

        val position = time.substringBefore('.') + if (cut > 0 && cutMs > 0) " / ${clock(cutMs)}" else ""
        return Update(withLabel(listOf(position, size, speed).filter { !it.startsWith("N/A") }.joinToString(" · ")), shown)
    }

    private fun overall(cutPercent: Int) =
        (((cut - 1) * 100 + cutPercent) / cuts.coerceAtLeast(1)).coerceIn(1, 99)

    private fun withLabel(text: String) = if (cut > 0 && cuts > 1) "${cutLabel(cut, cuts)} · $text" else text

    private fun clock(ms: Long): String {
        val seconds = (ms + 500) / 1000
        return listOf(seconds / 3600, seconds / 60 % 60, seconds % 60).joinToString(":") { it.toString().padStart(2, '0') }
    }

    companion object {
        private val cutRegex = Regex("""^\[SectionDownload] Cut (\d+): ([\d.]+) seconds""")
        private val statsRegex = Regex("""size=\s*(\S+).*?time=\s*(\S+).*?speed=\s*(\S+)""")
        private val stepRegex = Regex("""^\[[A-Z]\w+] """)

        /** How many cuts "1:10-2:30;5:00-6:00;" has */
        fun count(sections: String) = sections.split(";").count { it.isNotBlank() }
    }
}
