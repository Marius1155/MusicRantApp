package app.musicrant.ui.components

import app.musicrant.core.platform.PickedMedia
import app.musicrant.core.platform.writeTempFile

/**
 * A playable file path for a picked/recorded video. Videos are files already (D17); only a
 * clip that came in as bytes gets one temp copy, made the first time it's needed, kept on the
 * clip itself.
 */
fun localVideoPath(media: PickedMedia): String =
    media.path ?: media.localPath ?: writeTempFile(media.bytes, "mp4").also { media.localPath = it }
