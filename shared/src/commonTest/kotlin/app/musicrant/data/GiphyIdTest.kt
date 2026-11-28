package app.musicrant.data

import app.musicrant.data.giphy.giphyIdFromUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GiphyIdTest {
    @Test
    fun readsTheIdFromEveryGiphyUrlShape() {
        assertEquals("abc123", giphyIdFromUrl("https://media1.giphy.com/media/abc123/200w.gif?cid=x&rid=200w.gif"))
        assertEquals("abc123", giphyIdFromUrl("https://media.giphy.com/media/v1.Y2lkPTc5/abc123/giphy.gif"))
        assertEquals("abc123", giphyIdFromUrl("https://i.giphy.com/abc123.gif"))
    }

    @Test
    fun rejectsOtherHosts() {
        assertNull(giphyIdFromUrl("https://evil.com/media/abc123/200w.gif"))
        assertNull(giphyIdFromUrl("https://notgiphy.com/media/abc123/200w.gif"))
        assertNull(giphyIdFromUrl("http://media1.giphy.com/media/abc123/200w.gif"))
    }
}
