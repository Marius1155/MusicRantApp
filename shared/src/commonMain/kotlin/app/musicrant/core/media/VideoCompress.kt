package app.musicrant.core.media

import app.musicrant.core.platform.deleteFile
import app.musicrant.core.platform.exportVideo
import app.musicrant.core.platform.fileSize
import app.musicrant.core.platform.videoInfo

// What the server transcodes to anyway; nothing above it is ever shown.
const val UPLOAD_MAX_SIDE = 1280
// ~4 Mbit/s: clean at 720p, ~30 MB a minute instead of the 100+ MB a phone records.
const val UPLOAD_BITRATE = 4_000_000
// A clip already at upload size and about this rate (the editor exports at it) isn't re-encoded.
private const val ALREADY_COMPRESSED_BITRATE = 5_000_000L
// Below this a clip is already small; re-encoding would only cost time and quality.
private const val SMALL_ENOUGH_BYTES = 8L * 1024 * 1024

/** The file to upload, and whether it's a new temp file the caller should delete afterwards. */
class UploadFile(val path: String, val isTemp: Boolean)

/**
 * Shrinks a clip before upload, the way Instagram/WhatsApp do on the phone: at most 1280px on
 * its longest side at ~4 Mbit/s. File to file, never in memory (D17). Hands back the original
 * when it's already small, when re-encoding wouldn't make it smaller, or when the device can't
 * re-encode it.
 */
suspend fun compressForUpload(path: String): UploadFile {
    val original = UploadFile(path, isTemp = false)
    val size = fileSize(path)
    if (size in 0..SMALL_ENOUGH_BYTES) return original
    val info = videoInfo(path) ?: return original
    if (info.durationMs <= 0) return original
    // Trimmed in the editor, which exports at these settings: a second pass would only cost time.
    val bitsPerSecond = size * 8 * 1000 / info.durationMs
    if (maxOf(info.width, info.height) <= UPLOAD_MAX_SIDE && bitsPerSecond <= ALREADY_COMPRESSED_BITRATE) return original
    val out = exportVideo(path, 0, info.durationMs, crop = null, maxSide = UPLOAD_MAX_SIDE, bitrate = UPLOAD_BITRATE)
        ?: return original
    val smaller = fileSize(out)
    if (smaller <= 0 || smaller >= size) {
        deleteFile(out)
        return original
    }
    return UploadFile(out, isTemp = true)
}
