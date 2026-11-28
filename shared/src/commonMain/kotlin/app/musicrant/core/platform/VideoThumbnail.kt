package app.musicrant.core.platform

/**
 * A frame a second into the clip at [path] (clips routinely open on black or a fade), as JPEG,
 * for previewing a video before it has been uploaded. Read from the file: the clip itself is
 * never loaded. The server builds the real poster from the transcode, but that takes tens of
 * seconds; this is what the composer and the freshly-created post show in the meantime.
 */
suspend fun videoThumbnail(path: String): ByteArray? =
    videoFrameJpeg(path, 1_000, 720) ?: videoFrameJpeg(path, 0, 720)
