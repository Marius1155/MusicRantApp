package app.musicrant.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    val out = ByteArray(size)
    out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class)
actual fun cropToSquareJpeg(bytes: ByteArray, offsetX: Float, offsetY: Float, maxSize: Int): ByteArray {
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    val image = UIImage.imageWithData(data) ?: error("Could not decode image")
    val cg = image.CGImage ?: error("Could not read image")
    val w = CGImageGetWidth(cg).toInt()
    val h = CGImageGetHeight(cg).toInt()
    val side = min(w, h)
    val x = ((w - side) * offsetX.coerceIn(0f, 1f)).roundToInt().coerceIn(0, w - side)
    val y = ((h - side) * offsetY.coerceIn(0f, 1f)).roundToInt().coerceIn(0, h - side)
    val cropped = CGImageCreateWithImageInRect(
        cg, CGRectMake(x.toDouble(), y.toDouble(), side.toDouble(), side.toDouble()),
    ) ?: error("Crop failed")
    val jpeg = UIImageJPEGRepresentation(UIImage.imageWithCGImage(cropped), 0.9) ?: error("Encode failed")
    // maxSize was accepted and then ignored here, so iOS uploaded full-resolution squares
    // while Android honoured it.
    return if (side > maxSize) downscaleJpeg(jpeg.toByteArray(), maxSize) else jpeg.toByteArray()
}
