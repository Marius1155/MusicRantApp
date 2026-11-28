package app.musicrant.core.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy

actual class CropSource(private val image: Image) {
    actual val bitmap: ImageBitmap = image.toComposeImageBitmap()
    actual val width: Int get() = image.width
    actual val height: Int get() = image.height

    actual fun export(left: Int, top: Int, width: Int, height: Int, outWidth: Int, outHeight: Int): ByteArray {
        val surface = Surface.makeRasterN32Premul(outWidth, outHeight)
        surface.canvas.drawImageRect(
            image,
            Rect.makeXYWH(left.toFloat(), top.toFloat(), width.toFloat(), height.toFloat()),
            Rect.makeWH(outWidth.toFloat(), outHeight.toFloat()),
        )
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 92)?.bytes
            ?: error("Couldn't encode the crop")
    }
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun loadCropSource(bytes: ByteArray, maxSide: Int): CropSource? = withContext(Dispatchers.Default) {
    if (bytes.isEmpty()) return@withContext null
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    val picked = UIImage.imageWithData(data) ?: return@withContext null
    // Drawing a UIImage applies its orientation, so this yields upright pixels (and caps size).
    val (w, h) = picked.size.useContents { width to height }
    val scale = minOf(1.0, maxSide / maxOf(w, h))
    val target = CGSizeMake(w * scale, h * scale)
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply { this.scale = 1.0 }
    val upright = UIGraphicsImageRenderer(size = target, format = format).imageWithActions { _ ->
        picked.drawInRect(CGRectMake(0.0, 0.0, w * scale, h * scale))
    }
    val jpeg = UIImageJPEGRepresentation(upright, 0.95) ?: return@withContext null
    val out = ByteArray(jpeg.length.toInt())
    out.usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) }
    CropSource(Image.makeFromEncoded(out))
}
