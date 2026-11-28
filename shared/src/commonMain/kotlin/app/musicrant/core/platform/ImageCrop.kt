package app.musicrant.core.platform

/**
 * Crops [bytes] to a centered square, biased by [offsetX]/[offsetY] (each in [0,1], 0.5 =
 * centered) along the image's longer axis, downscaled so the side is at most [maxSize] px,
 * and re-encoded as JPEG. Matches a WYSIWYG square preview using the same offsets.
 */
expect fun cropToSquareJpeg(bytes: ByteArray, offsetX: Float, offsetY: Float, maxSize: Int = 1200): ByteArray
