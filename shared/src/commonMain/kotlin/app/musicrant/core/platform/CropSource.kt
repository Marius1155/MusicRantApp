package app.musicrant.core.platform

import androidx.compose.ui.graphics.ImageBitmap

/**
 * A picked image made upright (EXIF orientation applied) and capped in size, ready to crop.
 *
 * The cropper shows [bitmap] and exports from the same pixels, so the rectangle the user framed
 * is exactly what gets cropped. Cropping straight from the file would not be: phone cameras
 * store photos sideways plus an orientation flag, which previews honour and raw decoders ignore.
 */
expect class CropSource {
    val bitmap: ImageBitmap
    val width: Int
    val height: Int

    /** JPEG of the [width]x[height] source rect at ([left], [top]), scaled to [outWidth]x[outHeight]. */
    fun export(left: Int, top: Int, width: Int, height: Int, outWidth: Int, outHeight: Int): ByteArray
}

/** Null when the bytes aren't a decodable image. [maxSide] caps memory for huge photos. */
expect suspend fun loadCropSource(bytes: ByteArray, maxSide: Int = 3000): CropSource?
