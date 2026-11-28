package app.musicrant.core.media

import app.musicrant.data.media.sniffContentType
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * MediaPicker.android.kt names every gallery file ".jpg" whatever it is, so the content type
 * has to come from the bytes: S3 signs it, and the backend re-derives the real format anyway.
 */
class SniffContentTypeTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun detectsJpeg() {
        assertEquals("image/jpeg", sniffContentType(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 0, 0, 0)))
    }

    @Test
    fun detectsPng() {
        assertEquals("image/png", sniffContentType(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
    }

    @Test
    fun detectsWebp() {
        val webp = "RIFF____WEBPVP8 ".encodeToByteArray()
        assertEquals("image/webp", sniffContentType(webp))
    }

    @Test
    fun detectsHeicFromAnAndroidGalleryPick() {
        val heic = ByteArray(4) + "ftypheic".encodeToByteArray()
        assertEquals("image/heic", sniffContentType(heic))
    }

    @Test
    fun fallsBackToJpegOnAnythingElse() {
        assertEquals("image/jpeg", sniffContentType(bytes(1, 2, 3)))
    }
}
