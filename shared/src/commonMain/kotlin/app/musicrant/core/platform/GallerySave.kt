package app.musicrant.core.platform

/** Writes [bytes] to the photo library (Photos / the gallery). False if not allowed or failed. */
expect suspend fun saveToGallery(bytes: ByteArray, isVideo: Boolean, isGif: Boolean = false): Boolean
