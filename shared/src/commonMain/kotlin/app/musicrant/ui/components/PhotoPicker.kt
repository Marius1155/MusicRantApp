package app.musicrant.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import app.musicrant.core.platform.cameraAvailable
import app.musicrant.core.platform.pickMedia
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.launch

/**
 * Take or pick a photo, crop it to [spec], and get the cropped JPEG in [onCropped]. Returns the
 * launcher: call it with true for the camera, false for the library. Hosts the cropper itself.
 */
@Composable
fun rememberCroppedPhotoPicker(spec: CropSpec, onCropped: (ByteArray) -> Unit): (fromCamera: Boolean) -> Unit {
    val scope = rememberCoroutineScope()
    val deliver by rememberUpdatedState(onCropped)
    val focus = LocalFocusManager.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    var shooting by remember { mutableStateOf(false) }
    pending?.let { bytes ->
        ImageCropperDialog(
            bytes = bytes,
            spec = spec,
            onCancel = { pending = null },
            onCropped = { pending = null; deliver(it) },
        )
    }
    if (shooting) {
        // Our own camera, photos only here.
        CameraScreen(allowVideo = false, onResult = { result ->
            shooting = false
            if (result is CameraResult.Photo) pending = result.bytes
        })
    }
    return remember(spec) {
        { fromCamera ->
            // Put the keyboard away first: it going away under the cropper closed it.
            focus.clearFocus(force = true)
            if (fromCamera) {
                shooting = true
            } else {
                scope.launch {
                    val media = pickMedia(video = false)
                    if (media != null && !media.isVideo) pending = media.bytes
                }
            }
        }
    }
}

/**
 * The in-app camera for attachments (posts, messages): a photo goes through the cropper and
 * arrives cropped in [onPhoto]; a video arrives as a file path in [onVideo] (the receiver
 * owns and deletes it). [allowVideo] can switch video off (e.g. a post that already has photos).
 */
@Composable
fun rememberCameraCapture(
    allowVideo: () -> Boolean = { true },
    onPhoto: (ByteArray) -> Unit,
    onVideo: (String) -> Unit,
): () -> Unit {
    val photo by rememberUpdatedState(onPhoto)
    val video by rememberUpdatedState(onVideo)
    val videoOk by rememberUpdatedState(allowVideo)
    val focus = LocalFocusManager.current
    var open by remember { mutableStateOf<Boolean?>(null) } // null = closed, else allowVideo
    var shot by remember { mutableStateOf<ByteArray?>(null) }
    open?.let { withVideo ->
        CameraScreen(allowVideo = withVideo, onResult = { result ->
            open = null
            when (result) {
                is CameraResult.Photo -> shot = result.bytes
                is CameraResult.Video -> video(result.path)
                null -> Unit
            }
        })
    }
    shot?.let { bytes ->
        ImageCropperDialog(
            bytes = bytes,
            spec = CropSpec.Photo,
            onCancel = { shot = null },
            onCropped = { shot = null; photo(it) },
        )
    }
    return remember { { focus.clearFocus(force = true); open = videoOk() } }
}

/**
 * Opens [ImageCropperDialog] for bytes the caller already has (re-cropping an attached photo),
 * with the keyboard put away first for the same reason as above.
 */
@Composable
fun rememberRecropper(spec: CropSpec, onCropped: (ByteArray) -> Unit): (ByteArray) -> Unit {
    val deliver by rememberUpdatedState(onCropped)
    val focus = LocalFocusManager.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    pending?.let { bytes ->
        ImageCropperDialog(
            bytes = bytes,
            spec = spec,
            onCancel = { pending = null },
            onCropped = { pending = null; deliver(it) },
        )
    }
    return remember(spec) { { bytes -> focus.clearFocus(force = true); pending = bytes } }
}

/** "Take photo / Choose from library (/ Remove)" for anything that has a picture. */
@Composable
fun PhotoSourceMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onPick: (fromCamera: Boolean) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    AppMenu(expanded = expanded, onDismiss = onDismiss) {
        if (cameraAvailable()) {
            AppMenuItem("Take photo", icon = AppIcons.Camera, onClick = { onDismiss(); onPick(true) })
        }
        AppMenuItem("Choose from library", icon = AppIcons.Image, onClick = { onDismiss(); onPick(false) })
        onRemove?.let { remove ->
            AppMenuItem("Remove", icon = AppIcons.Delete, destructive = true, onClick = { onDismiss(); remove() })
        }
    }
}
