package app.musicrant.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Re-encodes [bytes] as JPEG with the longest side bounded by [maxDimension], preserving
 * aspect and EXIF orientation. Never enlarges.
 *
 * Uploading a 20 MP camera photo to end up as a 512px avatar wastes the user's data and can
 * exceed the server's upload cap. The server bounds the stored renditions anyway; this bounds
 * what crosses the network.
 */
expect fun downscaleJpeg(bytes: ByteArray, maxDimension: Int): ByteArray

/** [downscaleJpeg] off the main thread: decoding and re-encoding a photo takes long enough to drop frames. */
suspend fun downscaleJpegAsync(bytes: ByteArray, maxDimension: Int): ByteArray =
    withContext(Dispatchers.Default) { downscaleJpeg(bytes, maxDimension) }
