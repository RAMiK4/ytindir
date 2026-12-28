package com.deniscerri.ytdl

import com.deniscerri.ytdl.work.CutProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CutProgressTest {
    private fun reader(cuts: Int) = CutProgress(cuts, "Preparing") { n, total -> "Cut $n/$total" }
    private fun CutProgress.show(line: String, progress: Int = 99) = read(line, progress)?.let { it.text to it.progress }

    @Test
    fun progressGoesThroughAllTheCuts() {
        val p = reader(5)
        assertEquals("Cut 1/5 · Preparing" to 1, p.show("[SectionDownload] Cut 1: 90.000 seconds"))
        assertEquals("Cut 1/5 · 00:00:45 / 00:01:30 · 512KiB · 1.83x" to 10,
            p.show("size=     512KiB time=00:00:45.01 bitrate= 104.3kbits/s speed=1.83x elapsed=0:00:24.00"))
        assertEquals("Cut 2/5 · Preparing" to 20, p.show("[SectionDownload] Cut 2: 120.000 seconds"))
        assertEquals("Cut 2/5 · Preparing" to 20, p.show("size=       0KiB time=00:00:00.00 bitrate=   0.0kbits/s speed=N/A"))
        assertEquals("Cut 2/5 · 00:01:59 / 00:02:00 · 1426KiB · 1.13e+03x" to 39,
            p.show("size=     256KiB time=00:00:10.00 bitrate=1kbits/s speed=9x    size=    1426KiB time=00:01:59.98 bitrate=  97.3kbits/s speed=1.13e+03x"))
        assertEquals("Cut 2/5 · [ExtractAudio] Destination: a.mp3" to 39, p.show("[ExtractAudio] Destination: a.mp3"))
        assertEquals(99, reader(5).run { show("[SectionDownload] Cut 5: 60.000 seconds"); show("size= 1KiB time=00:01:00.00 bitrate=1 speed=1x") }?.second)
    }

    @Test
    fun ffmpegsOwnLinesAreNotShown() {
        val p = reader(1)
        assertEquals("Preparing" to 1, p.show("[SectionDownload] Cut 1: 60.000 seconds"))
        listOf("Input #0, matroska,webm, from 'http://127.0.0.1:41079/f401':", "[out#0/webm @ 0x55] video:0kB", "    encoder : google",
            "[download] Destination: a.webm", "frame=    0 fps=0.0 q=-1.0 size=       0KiB time=N/A bitrate=N/A speed=N/A")
            .forEach { assertNull(it, p.show(it)) }
        assertEquals("00:00:30 / 00:01:00 · 1KiB · 1x" to 50, p.show("size= 1KiB time=00:00:30.00 bitrate=1 speed=1x"))
    }

    @Test
    fun wholeVideosShowTheirLines() {
        val p = reader(0)
        assertEquals("[download]  12.0% of 5MiB" to 12, p.show("[download]  12.0% of 5MiB", 12))
        assertEquals("00:00:30 · 1KiB · 1x" to 99, p.show("size= 1KiB time=00:00:30.00 bitrate=1 speed=1x"))
    }

    @Test
    fun countsCuts() {
        assertEquals(2, CutProgress.count("1:10-2:30;5:00-6:00;"))
        assertEquals(0, CutProgress.count(""))
    }
}
