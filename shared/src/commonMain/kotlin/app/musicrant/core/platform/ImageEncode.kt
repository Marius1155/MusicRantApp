package app.musicrant.core.platform

import androidx.compose.ui.graphics.ImageBitmap

/** [image] as JPEG bytes (for saving something the app drew to the photo library). */
expect fun encodeJpeg(image: ImageBitmap, quality: Int = 95): ByteArray
