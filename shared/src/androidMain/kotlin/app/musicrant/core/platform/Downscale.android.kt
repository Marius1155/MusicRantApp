package app.musicrant.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

actual fun downscaleJpeg(bytes: ByteArray, maxDimension: Int): ByteArray {
    // Two-pass decode: measure first, then subsample, so a 48MP photo does not allocate a
    // full-size bitmap only to be thrown away.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longest = max(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) error("Could not decode image")

    val options = BitmapFactory.Options().apply {
        inSampleSize = generateSequence(1) { it * 2 }.first { longest / it <= maxDimension * 2 }
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        ?: error("Could not decode image")

    val scaled = decoded.boundedTo(maxDimension)
    // BitmapFactory drops EXIF, and we re-encode without it, so the rotation has to be baked
    // in here or the photo uploads sideways.
    val oriented = scaled.rotatedBy(exifRotation(bytes))

    val out = ByteArrayOutputStream()
    oriented.compress(Bitmap.CompressFormat.JPEG, 90, out)
    return out.toByteArray()
}

private fun Bitmap.boundedTo(maxDimension: Int): Bitmap {
    val longest = max(width, height)
    if (longest <= maxDimension) return this
    val scale = maxDimension.toFloat() / longest
    return Bitmap.createScaledBitmap(
        this,
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
        true,
    )
}

private fun Bitmap.rotatedBy(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun exifRotation(bytes: ByteArray): Int =
    runCatching {
        when (ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)
