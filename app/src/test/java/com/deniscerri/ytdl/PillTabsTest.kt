package com.deniscerri.ytdl

import com.deniscerri.ytdl.ui.downloadcard.PillTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PillTabsTest {
    private fun widths(fit: PillTabs.Fit) = fit.weights.map { it / fit.weights.sum() * fit.width }

    @Test
    fun shortNamesKeepEqualTabs() {
        // Ses, Video, Görsel
        assertEquals(PillTabs.Fit(280f, listOf(1f, 1f, 1f), 1f), PillTabs.fit(listOf(26f, 42f, 46f), 20f, 280f, 328f))
    }

    @Test
    fun aLongNameGetsAWiderTab() {
        // Аудио, Видео, Изображение
        val names = listOf(46f, 46f, 98f)
        val fit = PillTabs.fit(names, 20f, 280f, 328f)
        assertEquals(280f, fit.width, 0f)
        assertEquals(1f, fit.textScale, 0f)
        widths(fit).zip(names).forEach { (tab, name) -> assertTrue(tab >= name + 20f - 0.01f) }
    }

    @Test
    fun withLargeTextThePillGrowsAndThenTheTextShrinks() {
        val grown = PillTabs.fit(listOf(60f, 60f, 127f), 20f, 280f, 328f)
        assertEquals(307f, grown.width, 0.01f)
        assertEquals(1f, grown.textScale, 0f)

        val names = listOf(92f, 92f, 196f)
        val shrunk = PillTabs.fit(names, 20f, 280f, 328f)
        assertEquals(328f, shrunk.width, 0f)
        assertTrue(shrunk.textScale in 0.6f..0.75f)
        widths(shrunk).zip(names).forEach { (tab, name) -> assertTrue(tab >= name * shrunk.textScale + 20f - 0.01f) }
    }
}
