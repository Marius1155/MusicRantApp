package app.musicrant.core.links

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShareLinksTest {
    @Test
    fun everyTypeRoundTrips() {
        for (type in listOf("reviews", "projects", "songs", "music_videos", "performance_videos", "covers", "events", "event_series", "artists")) {
            val url = ShareLinks.urlFor(type, 42)!!
            assertEquals(LinkTarget(type, 42), ShareLinks.parse(url), url)
        }
    }

    @Test
    fun acceptsSchemeWwwQueryAndTrailingSlash() {
        assertEquals(LinkTarget("reviews", 7), ShareLinks.parse("musicrant://posts/7"))
        assertEquals(LinkTarget("event_series", 3), ShareLinks.parse("https://www.musicrant.app/event-series/3/?utm=x"))
    }

    @Test
    fun rejectsOtherHostsAndShapes() {
        assertNull(ShareLinks.parse("https://evil.app/posts/1"))
        assertNull(ShareLinks.parse("https://musicrant.app/posts/abc"))
        assertNull(ShareLinks.parse("https://musicrant.app/posts/1/extra"))
        assertNull(ShareLinks.parse("https://musicrant.app/"))
        assertNull(ShareLinks.parse("com.googleusercontent.apps.123:/oauth"))
    }
}
