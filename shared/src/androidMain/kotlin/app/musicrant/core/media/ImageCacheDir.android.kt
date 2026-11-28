package app.musicrant.core.media

import coil3.PlatformContext

actual fun imageCacheDir(context: PlatformContext): String = context.cacheDir.absolutePath
