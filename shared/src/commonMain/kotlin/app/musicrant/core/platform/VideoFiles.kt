package app.musicrant.core.platform

/** Writes [bytes] to a new file in the app's temp/cache directory; returns its absolute path. */
expect fun writeTempFile(bytes: ByteArray, extension: String): String

expect fun readFileBytes(path: String): ByteArray?

expect fun deleteFile(path: String)

/** A fresh path in the app's temp folder (swept after a day), for a file about to be written. */
expect fun newTempFilePath(extension: String): String

/** Size on disk in bytes, or -1 if the file isn't there. */
expect fun fileSize(path: String): Long

/**
 * PUTs the file at [path] to a presigned URL, streamed from disk with a Content-Length (S3
 * refuses chunked uploads), so a video is never held in memory whole (audit D17). Throws on a
 * failed upload.
 */
expect suspend fun putFile(url: String, headers: Map<String, String>, contentType: String, path: String)

/** A clip's size as it is displayed (rotation applied) and its length. */
data class VideoInfo(val width: Int, val height: Int, val durationMs: Long) {
    val aspect: Float get() = if (height > 0) width.toFloat() / height else 16f / 9f
}

expect suspend fun videoInfo(path: String): VideoInfo?

/** One frame at [atMs], upright, longest side at most [maxSide], as JPEG. */
expect suspend fun videoFrameJpeg(path: String, atMs: Long, maxSide: Int): ByteArray?

/**
 * Re-encodes [path] keeping only [startMs]..[endMs] and, if [crop] is set, only that rectangle
 * (in displayed pixels, see [VideoInfo]). Output is H.264/AAC MP4 with its longest side at most
 * [maxSide]. [bitrate] (bits/s) asks for a target video bitrate where the platform encoder
 * takes one (Android); iOS picks its own for the size. Returns the new file's path, or null if
 * the device couldn't do it.
 */
expect suspend fun exportVideo(
    path: String, startMs: Long, endMs: Long, crop: CropRect?, maxSide: Int = 1920, bitrate: Int? = null,
): String?

data class CropRect(val left: Int, val top: Int, val width: Int, val height: Int)
