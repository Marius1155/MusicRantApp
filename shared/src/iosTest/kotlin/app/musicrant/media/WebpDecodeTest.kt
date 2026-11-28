package app.musicrant.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Image

/**
 * Coil 3 decodes through SkiaImageDecoder on iOS, so serving WebP renditions only works if
 * Skia decodes WebP in the Compose Multiplatform iOS build. Fixtures are Pillow output at the
 * settings the backend will use.
 */
class WebpDecodeTest {

    @Test
    fun skiaDecodesLossyWebp() {
        val image = Image.makeFromEncoded(WEBP_LOSSY)
        assertEquals(64, image.width)
        assertEquals(48, image.height)
        assertTrue(image.imageInfo.bytesPerPixel > 0)
    }

    @Test
    fun skiaDecodesLosslessWebp() {
        val image = Image.makeFromEncoded(WEBP_LOSSLESS)
        assertEquals(64, image.width)
        assertEquals(48, image.height)
    }
}

private val WEBP_LOSSY = byteArrayOf(
    82, 73, 70, 70, -12, 0, 0, 0, 87, 69, 66, 80, 86, 80, 56, 32, -24, 0, 0, 0, -112, 7, 0, -99,
    1, 42, 64, 0, 48, 0, 62, 97, 40, -112, 69, 48, 48, 33, -95, 48, 26, -88, 2, 0, 12, 9, 102,
    62, -52, -96, 3, 124, 3, -52, 3, -29, -61, 122, 74, 126, -121, -20, 3, -95, 38, 19, 1, 33,
    22, 37, 70, -86, 16, 34, 10, 119, 127, -1, -20, -125, -51, 9, 77, 127, -109, -119, 127, -4,
    80, 0, -2, -8, 15, -117, -3, -33, -104, 79, -1, 77, -85, 117, 78, 75, 69, -115, 99, -126,
    -113, -2, 121, -80, 93, -14, -97, 120, -42, -57, 51, -105, 18, -86, 71, -65, 30, 42, 48, 86,
    43, 58, -77, 5, 26, -12, -115, 75, -24, -70, -68, 59, 92, -54, 121, 120, -41, -97, 17, -69,
    98, -67, -113, 124, 59, 126, -28, -9, 43, -110, -21, -19, 71, 28, 51, 1, -4, -92, 91, 116,
    40, -15, 35, -104, 127, -7, 45, -57, -74, -86, -26, 110, 14, 94, -66, 12, 21, -51, 46, 24,
    87, 57, -66, -112, 52, -80, -84, -6, 123, 61, -75, -67, -8, -76, 25, 14, 110, -57, 82, 103,
    60, 84, -12, -24, 47, 62, 6, 118, -122, -118, -89, -16, -16, 65, -8, 46, 72, -43, 107, 49,
    0, -61, -12, -18, 90, -59, -77, 11, 118, -81, 117, -108, -69, -12, 36, 5, 43, 60, -64, 0, 3,
    89, 32, 0
)

private val WEBP_LOSSLESS = byteArrayOf(
    82, 73, 70, 70, 52, 0, 0, 0, 87, 69, 66, 80, 86, 80, 56, 76, 40, 0, 0, 0, 47, 63, -64, 11,
    0, -71, 50, 68, -12, 63, 118, 17, -47, -1, -128, -102, -74, 13, -104, 78, -2, -64, -5, 87,
    4, -110, -74, 120, -37, 63, -128, 49, 1, 32, 110, -67, 0, -42, -1, 55
)
