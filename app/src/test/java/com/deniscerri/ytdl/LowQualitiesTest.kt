package com.deniscerri.ytdl

import com.deniscerri.ytdl.database.models.Format
import com.deniscerri.ytdl.util.QuickFormats
import org.junit.Assert.assertEquals
import org.junit.Test

/** The "All formats" list goes down to 144p on YouTube, once, and to 240p on other sites */
class LowQualitiesTest {
    private fun video(id: String, codec: String, height: Int, fps: String = "30") =
        Format(format_id = id, container = "mp4", vcodec = codec, acodec = "none", format_note = "${height}p", filesize = 1000, fps = fps)

    private val formats = listOf(
        video("597", "avc1.4d400b", 144, fps = "13"), video("394", "av01.0.00M.08", 144), video("278", "vp9", 144),
        video("160", "avc1.4d400c", 144), video("133", "avc1.4d4015", 240), video("137", "avc1.640028", 1080))

    @Test
    fun youtubeListsOne144p() {
        val listed = QuickFormats.oneVideoPerQuality(QuickFormats.withoutLowQualities(formats, lowest = 144))
        assertEquals(listOf("160", "133", "137"), listed.map { it.format_id })
    }

    @Test
    fun otherSitesStartAt240p() {
        assertEquals(listOf("133", "137"), QuickFormats.withoutLowQualities(formats).map { it.format_id })
    }

    @Test
    fun theCardsCapsulesStayAt240p() {
        assertEquals(listOf("137", "133"), QuickFormats.realVideoChoices(formats, lowest = 240).map { it.format_id })
    }
}
