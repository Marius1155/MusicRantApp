package app.musicrant.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

actual fun cropToSquareJpeg(bytes: ByteArray, offsetX: Float, offsetY: Float, maxSize: Int): ByteArray {
    val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: error("Could not decode image")
    val w = src.width
    val h = src.height
    val side = min(w, h)
    val x = ((w - side) * offsetX.coerceIn(0f, 1f)).roundToInt().coerceIn(0, w - side)
    val y = ((h - side) * offsetY.coerceIn(0f, 1f)).roundToInt().coerceIn(0, h - side)
    var square = Bitmap.createBitmap(src, x, y, side, side)
    if (side > maxSize) {
        square = Bitmap.createScaledBitmap(square, maxSize, maxSize, true)
    }
    val out = ByteArrayOutputStream()
    square.compress(Bitmap.CompressFormat.JPEG, 90, out)
    return out.toByteArray()
}
