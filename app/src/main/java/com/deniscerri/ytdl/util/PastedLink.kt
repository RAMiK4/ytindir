package com.deniscerri.ytdl.util

import com.deniscerri.ytdl.util.Extensions.getIDFromYoutubeURL
import com.deniscerri.ytdl.util.Extensions.isYoutubeChannelURL
import com.deniscerri.ytdl.util.Extensions.isYoutubeURL
import com.deniscerri.ytdl.util.Extensions.isYoutubeWatchVideosURL

/**
 * YTindir: a link pasted or typed on the home screen. When it is one video or post, its download card opens at
 * once and fills in while the link is read, as for links shared to YTindir; before, the home screen waited for
 * yt-dlp's whole answer first.
 */
object PastedLink {
    private val oneLink = Regex("""^https?://[^\s/]+/\S+$""", RegexOption.IGNORE_CASE)

    // links that look like a list: they go to the home screen's results, as before
    private val list = Regex(
        """/(?:playlists?|sets?|albums?|channels?|collections?|series|shows?|users?|c)(?:[/?#]|$)""" +
            """|[?&](?:list|playlist)=""" +
            // a profile, not a post
            """|tiktok\.com/@[^/?#]+/?(?:[?#]|$)""" +
            """|(?:instagram|twitter|soundcloud|twitch|\bx)\.(?:com|tv)/[^/?#]+/?(?:[?#]|$)""",
        RegexOption.IGNORE_CASE
    )

    /** the link whose card can open before it is read, null when [query] is a search, a list or no single link */
    fun forInstantCard(query: String): String? {
        val url = query.trim()
        if (!oneLink.matches(url) || url.endsWith(".txt", true)) return null
        if (url.isYoutubeURL()) {
            // (a video opened from a playlist, watch?v=...&list=..., is that one video)
            val oneVideo = url.getIDFromYoutubeURL()?.length == 11 && !url.contains("playlist?list=") &&
                !url.isYoutubeChannelURL() && !url.isYoutubeWatchVideosURL()
            return url.takeIf { oneVideo }
        }
        return url.takeUnless { list.containsMatchIn(it) }
    }
}
