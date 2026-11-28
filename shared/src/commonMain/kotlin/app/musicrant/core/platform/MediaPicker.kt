package app.musicrant.core.platform

/**
 * A file the user picked or recorded. A photo is held as bytes (it's small and gets cropped
 * and re-encoded anyway). A video is a file on disk, never read whole: from the picker through
 * trimming, compression and the streamed upload everything works on [path] (audit D17).
 */
class PickedMedia private constructor(
    private val data: ByteArray?,
    /** The video's file in the app's temp folder (null for a photo). */
    val path: String?,
    val fileName: String,
    val isVideo: Boolean,
) {
    /** A photo (or, from older code paths, a clip already in memory). */
    constructor(bytes: ByteArray, fileName: String, isVideo: Boolean = false) : this(bytes, null, fileName, isVideo)

    /** The photo's bytes. Reading a video whole is what this class avoids: use [path]. */
    val bytes: ByteArray get() = data ?: error("$fileName is a video file; use its path")

    /** The temp file in-memory bytes were written to for playback, once one was needed. */
    internal var localPath: String? = null

    companion object {
        /** A video already on disk (picker copy, camera recording, trimmed export). */
        fun videoFile(path: String, fileName: String = "video.mp4") = PickedMedia(null, path, fileName, true)
    }
}

/**
 * Opens the native photo/video picker and returns the chosen file, or null if the user
 * cancelled. [video] picks a video, otherwise a photo/GIF image.
 */
expect suspend fun pickMedia(video: Boolean): PickedMedia?

/** Opens the library for either a photo or a video (chat attachments); type is on [PickedMedia]. */
expect suspend fun pickGalleryMedia(): PickedMedia?

/** Whether this device has a camera to take a photo with (simulators don't). */
expect fun cameraAvailable(): Boolean

/** Opens the camera for a single photo; null if cancelled or there's no camera. */
expect suspend fun takePhoto(): PickedMedia?

/** Opens the camera to record one video (up to a minute); null if cancelled or no camera. */
expect suspend fun recordVideo(): PickedMedia?
