package com.deniscerri.ytdl

import com.deniscerri.ytdl.util.FileNameCleaner
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Cuts are saved as "Title 1", "Title 2"... */
class CutNamesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun files(vararg names: String) = folder.newFolder().also { dir ->
        names.forEach { File(dir, it).apply { parentFile!!.mkdirs(); writeText(it) } }
    }
    private fun names(dir: File) = dir.walk().filter { it.isFile }.map { it.relativeTo(dir).path }.toSet()

    @Test
    fun severalCutsAreNumberedInTheirOrder() {
        val dir = files(*(1..11).map { "cut$it Daha 17 28. Bölüm.mp3" }.toTypedArray(), "cut2 Daha 17 28. Bölüm.jpg", "cut2 Daha 17 28. Bölüm.en.vtt")
        FileNameCleaner.cleanFolder(dir)
        FileNameCleaner.numberFolder(dir, true) { listOf("Daha 17 28. Bölüm.mp3") }
        assertEquals((1..11).map { "Daha 17 28. Bölüm $it.mp3" }.toSet() + "Daha 17 28. Bölüm 2.jpg" + "Daha 17 28. Bölüm 2.en.vtt", names(dir))
        assertEquals("cut10 Daha 17 28. Bölüm.mp3", File(dir, "Daha 17 28. Bölüm 10.mp3").readText())
    }

    @Test
    fun laterCutsGoOnFromTheLastNumber() {
        val dir = files("cut1 Song.mp3", "cut2 Song.mp3", "Youtube/cut1 Song.mp3")
        FileNameCleaner.numberFolder(dir, true) { if (it.isEmpty()) listOf("Song 1.mp3", "Song 2.mp3") else listOf("Song 1.mp3") }
        assertEquals(setOf("Song 3.mp3", "Song 4.mp3", "Youtube/Song 2.mp3"), names(dir))
    }

    @Test
    fun oneCutAndMergedCuts() {
        val one = files("cut1 paper.mp4")
        FileNameCleaner.numberFolder(one, false) { emptyList() }
        assertEquals(setOf("cut1 paper 1.mp4"), names(one)) // a title of its own, not the mark
        val merged = files("cut1 Song [merged].mp3")
        FileNameCleaner.numberFolder(merged, true) { emptyList() }
        assertEquals(setOf("Song 1.mp3"), names(merged))
        val restricted = files("cut1_Song.mp3")
        FileNameCleaner.numberFolder(restricted, true, "_") { emptyList() }
        assertEquals(setOf("Song_1.mp3"), names(restricted))
    }

    @Test
    fun filesSavedInTheirFolder() {
        val dir = files("cut1 Song.mp3", "cut2 Song.mp3", "Song 1.mp3")
        val saved = listOf("cut1 Song.mp3", "cut2 Song.mp3").map { File(FileNameCleaner.numberDownloadedFile(File(dir, it).path, true)).name }
        assertEquals(listOf("Song 2.mp3", "Song 3.mp3"), saved)
        assertEquals("Song 1.mp3", File(dir, "Song 1.mp3").readText())
    }

    @Test
    fun templates() {
        assertEquals("cut%(autonumber)d Song", FileNameCleaner.cutTemplate("Song"))
        assertEquals("%(uploader)s/cut%(autonumber)d %(upload_date>%Y/%m)s Song", FileNameCleaner.cutTemplate("%(uploader)s/%(upload_date>%Y/%m)s Song"))
        assertEquals("cut%(autonumber)d %(title)s", FileNameCleaner.cutTemplate(""))
    }
}
