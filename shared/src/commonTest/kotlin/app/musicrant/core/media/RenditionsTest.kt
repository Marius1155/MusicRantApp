package app.musicrant.core.media

import kotlin.test.Test
import kotlin.test.assertEquals

class RenditionsTest {

    private val cover = "https://media.musicrant.app/covers/rg_abc/v3/w1024.webp"

    @Test
    fun roundsUpToTheNextRung() {
        assertEquals("https://media.musicrant.app/covers/rg_abc/v3/w256.webp", sizedUrl(cover, 168))
        assertEquals("https://media.musicrant.app/covers/rg_abc/v3/w128.webp", sizedUrl(cover, 128))
        assertEquals("https://media.musicrant.app/covers/rg_abc/v3/w512.webp", sizedUrl(cover, 504))
    }

    @Test
    fun neverExceedsTheCeilingInTheUrl() {
        assertEquals(cover, sizedUrl(cover, 1600))
        val avatar = "https://media.musicrant.app/users/7/profile/v1/w512.webp"
        assertEquals(avatar, sizedUrl(avatar, 2048))
    }

    @Test
    fun leavesForeignAndUnsizedUrlsAlone() {
        val giphy = "https://media.giphy.com/media/abc/giphy.gif"
        assertEquals(giphy, sizedUrl(giphy, 200))
        val cloudinary = "https://res.cloudinary.com/x/image/upload/v1/album_covers/rg_y.jpg"
        assertEquals(cloudinary, sizedUrl(cloudinary, 200))
        assertEquals(cover, sizedUrl(cover, 0))
    }

    @Test
    fun preservesVersionAndPrefix() {
        val banner = "https://media.musicrant.app/users/42/banner/v11/w2048.webp"
        assertEquals("https://media.musicrant.app/users/42/banner/v11/w1024.webp", sizedUrl(banner, 900))
    }

    @Test
    fun mapsYoutubeThumbnailsToNamedSizes() {
        val yt = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/default.jpg", sizedUrl(yt, 100))
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/mqdefault.jpg", sizedUrl(yt, 300))
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg", sizedUrl(yt, 470))
        // never maxresdefault: it 404s on many videos
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/sddefault.jpg", sizedUrl(yt, 1400))
    }
}
