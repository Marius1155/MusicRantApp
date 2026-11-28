package app.musicrant.core.platform

import kotlinx.coroutines.flow.StateFlow

/** Plays short remote audio previews (Apple Music clips), one at a time. */
expect class AudioPlayer() {
    /** URL of the clip currently playing, or null when stopped/finished. */
    val playingUrl: StateFlow<String?>

    /** Start playing [url], or stop it if it is already the one playing. */
    fun toggle(url: String)

    fun stop()

    /** Free native resources; call from the owner's onCleared(). */
    fun release()
}
