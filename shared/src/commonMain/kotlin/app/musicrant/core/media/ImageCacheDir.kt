package app.musicrant.core.media

import coil3.PlatformContext

/** Platform cache directory for the image disk cache. */
expect fun imageCacheDir(context: PlatformContext): String
