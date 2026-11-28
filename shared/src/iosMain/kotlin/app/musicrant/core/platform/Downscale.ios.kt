package app.musicrant.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalForeignApi::class)
actual fun downscaleJpeg(bytes: ByteArray, maxDimension: Int): ByteArray {
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    val image = UIImage.imageWithData(data) ?: error("Could not decode image")

    // UIImage.size is in points and already reflects the EXIF orientation; drawing into a
    // context bakes that rotation in, which is what we want since the JPEG we produce carries
    // no EXIF of its own.
    val width = image.size.useContents { this.width }
    val height = image.size.useContents { this.height }
    val longest = max(width, height)
    if (longest <= 0.0) error("Could not read image")

    val scale = if (longest <= maxDimension) 1.0 else maxDimension / longest
    val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
    val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)

    UIGraphicsBeginImageContextWithOptions(
        CGSizeMake(targetWidth.toDouble(), targetHeight.toDouble()), false, 1.0
    )
    image.drawInRect(
        CGRectMake(0.0, 0.0, targetWidth.toDouble(), targetHeight.toDouble())
    )
    val resized = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()

    val jpeg = UIImageJPEGRepresentation(resized ?: image, 0.9) ?: error("Encode failed")
    return jpeg.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    val out = ByteArray(size)
    out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
