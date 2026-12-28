package com.deniscerri.ytdl

import com.deniscerri.ytdl.database.Converters
import com.deniscerri.ytdl.database.models.ChapterItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    // a result saved without chapters crashed the home screen when it was read back
    @Test
    fun aResultWithoutChaptersIsReadBack() {
        assertEquals(listOf<ChapterItem>(), converters.stringToListOfChapters(converters.listOfChaptersToString(null)))
        assertEquals(listOf<ChapterItem>(), converters.stringToListOfChapters(null))
        assertEquals(listOf<ChapterItem>(), converters.stringToListOfChapters("[]"))
    }
}
