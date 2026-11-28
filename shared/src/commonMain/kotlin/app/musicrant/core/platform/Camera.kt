package app.musicrant.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The in-app camera's engine; its UI is ours (ui/components/CameraScreen.kt). Values are Compose
 * state. Photos come back as upright JPEG, videos as a file path (delete it when done).
 */
interface CameraController {
    val isFront: Boolean
    val flashOn: Boolean
    val isRecording: Boolean
    /** False until the camera is running (and on devices/simulators without one). */
    val isReady: Boolean

    fun flip()
    fun toggleFlash()
    suspend fun takePhoto(): ByteArray?
    /** Starts recording; it stops by itself at [maxMs]. False if it couldn't start. */
    fun startRecording(maxMs: Long): Boolean
    /** Stops (or waits for a stop that already happened) and returns the clip's path. */
    suspend fun stopRecording(): String?
}

/** Asks for the camera (and the microphone when [withMic]); true once the camera is allowed. */
expect suspend fun ensureCameraPermission(withMic: Boolean): Boolean

@Composable
expect fun rememberCameraController(video: Boolean): CameraController

/** The live preview, filling [modifier] (cropped to fill, like the system camera). */
@Composable
expect fun CameraPreview(controller: CameraController, modifier: Modifier)
