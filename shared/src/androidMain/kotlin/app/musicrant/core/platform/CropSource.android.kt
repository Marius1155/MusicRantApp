package app.musicrant.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual class CropSource(private val source: Bitmap) {
    actual val bitmap: ImageBitmap = source.asImageBitmap()
    actual val width: Int get() = source.width
    actual val height: Int get() = source.height

    actual fun export(left: Int, top: Int, width: Int, height: Int, outWidth: Int, outHeight: Int): ByteArray {
        val x = left.coerceIn(0, source.width - 1)
        val y = top.coerceIn(0, source.height - 1)
        val w = width.coerceIn(1, source.width - x)
        val h = height.coerceIn(1, source.height - y)
        val cut = Bitmap.createBitmap(source, x, y, w, h)
        val sized = if (w == outWidth && h == outHeight) cut else Bitmap.createScaledBitmap(cut, outWidth, outHeight, true)
        return ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }
}

actual suspend fun loadCropSource(bytes: ByteArray, maxSide: Int): CropSource? = withContext(Dispatchers.Default) {
    // Decode at a power-of-two reduction first, so a 50-megapixel photo never lands in memory whole.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return@withContext null

    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
        }
        val longest = maxOf(decoded.width, decoded.height)
        if (longest > maxSide) postScale(maxSide.toFloat() / longest, maxSide.toFloat() / longest)
    }
    val upright = if (matrix.isIdentity) decoded
        else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    CropSource(upright)
}
