package com.deniscerri.ytdl

import com.deniscerri.ytdl.util.PastedLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PastedLinkTest {
    @Test
    fun oneVideoOrPostOpensItsCardAtOnce() {
        listOf(
            "https://youtu.be/dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ&list=PL123&index=2",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ?feature=share",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.instagram.com/reel/C1a2b3/",
            "https://x.com/someone/status/1234567890",
            "https://vm.tiktok.com/ZMabc/",
            "https://www.tiktok.com/@someone/video/123",
            "https://soundcloud.com/artist/track",
            "https://fb.watch/abc/",
            "https://vimeo.com/123456",
        ).forEach { assertEquals(it, PastedLink.forInstantCard(it)) }
        assertEquals("https://youtu.be/dQw4w9WgXcQ", PastedLink.forInstantCard(" https://youtu.be/dQw4w9WgXcQ\n"))
    }

    @Test
    fun searchesAndListsAreReadFirst() {
        listOf(
            "daha 17", "", "https://youtube.com", "youtu.be/dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ https://youtu.be/dQw4w9WgXcR",
            "https://www.youtube.com/playlist?list=PL123456789012",
            "https://www.youtube.com/@channel",
            "https://www.youtube.com/@channel/videos",
            "https://www.youtube.com/channel/UCabcdefghijk",
            "https://www.youtube.com/watch_videos?video_ids=dQw4w9WgXcQ,dQw4w9WgXcR",
            "https://soundcloud.com/artist/sets/album",
            "https://soundcloud.com/artist",
            "https://artist.bandcamp.com/album/name",
            "https://www.tiktok.com/@someone",
            "https://x.com/someone",
            "https://example.com/list.txt",
        ).forEach { assertNull(it, PastedLink.forInstantCard(it)) }
    }
}
