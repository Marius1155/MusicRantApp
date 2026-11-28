package app.musicrant.core.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MirrorMode
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController as CameraXController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

actual suspend fun ensureCameraPermission(withMic: Boolean): Boolean {
    val activity = ActivityProvider.current as? ComponentActivity ?: return false
    val wanted = buildList {
        add(Manifest.permission.CAMERA)
        if (withMic) add(Manifest.permission.RECORD_AUDIO)
    }
    val missing = wanted.filter { ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED }
    if (missing.isEmpty()) return true
    val result: Map<String, Boolean> = suspendCancellableCoroutine { cont ->
        val key = "camera_perm_${UUID.randomUUID()}"
        var launcher: ActivityResultLauncher<Array<String>>? = null
        launcher = activity.activityResultRegistry.register(key, RequestMultiplePermissions()) { granted ->
            launcher?.unregister()
            cont.resume(granted)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        launcher.launch(missing.toTypedArray())
    }
    return result[Manifest.permission.CAMERA] ?: (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
}

private class AndroidCamera(
    private val context: android.content.Context,
    owner: LifecycleOwner,
    private val video: Boolean,
) : CameraController {
    val cx = LifecycleCameraController(context).apply {
        setEnabledUseCases(
            if (video) CameraXController.IMAGE_CAPTURE or CameraXController.VIDEO_CAPTURE else CameraXController.IMAGE_CAPTURE,
        )
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        // 720p is plenty (the server transcodes to 1280 anyway) and keeps uploads small.
        videoCaptureQualitySelector = QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
        imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
        // Selfie clips come out the way the preview showed them (photos are flipped in takePhoto).
        videoCaptureMirrorMode = MirrorMode.MIRROR_MODE_ON_FRONT_ONLY
        bindToLifecycle(owner)
    }
    private val executor = ContextCompat.getMainExecutor(context)

    override var isFront by mutableStateOf(false)
    override var flashOn by mutableStateOf(false)
    override var isRecording by mutableStateOf(false)
    override val isReady: Boolean get() = true

    private var recording: Recording? = null
    private var finished: CompletableDeferred<String?>? = null

    override fun flip() {
        if (isRecording) return
        isFront = !isFront
        cx.cameraSelector = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }

    override fun toggleFlash() {
        flashOn = !flashOn
        cx.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        if (isRecording) cx.enableTorch(flashOn)
    }

    override suspend fun takePhoto(): ByteArray? {
        val image: ImageProxy? = suspendCancellableCoroutine { cont ->
            cx.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) { cont.resume(image) }
                override fun onError(exception: ImageCaptureException) { cont.resume(null) }
            })
        }
        image ?: return null
        val mirror = isFront
        return withContext(Dispatchers.Default) {
            try {
                // Make it upright here, so nothing downstream has to know about sensor rotation, and
                // mirror selfies so they match the (mirrored) preview.
                val raw = image.toBitmap()
                val rotation = image.imageInfo.rotationDegrees
                val upright = if (rotation != 0 || mirror) {
                    val m = Matrix().apply {
                        postRotate(rotation.toFloat())
                        if (mirror) postScale(-1f, 1f)
                    }
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                } else raw
                ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
            } finally {
                image.close()
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startRecording(maxMs: Long): Boolean {
        if (!video || isRecording) return false
        val file = File(context.cacheDir.resolve("media").apply { mkdirs() }, "rec_${System.nanoTime()}.mp4")
        val done = CompletableDeferred<String?>()
        finished = done
        val withMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        recording = cx.startRecording(
            FileOutputOptions.Builder(file).setDurationLimitMillis(maxMs).build(),
            AudioConfig.create(withMic),
            executor,
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                isRecording = false
                cx.enableTorch(false)
                // Hitting the length limit ends it with an "error" but a perfectly good file.
                val ok = file.exists() && file.length() > 0 &&
                    (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED)
                done.complete(if (ok) file.absolutePath else null.also { file.delete() })
            }
        }
        isRecording = true
        if (flashOn) cx.enableTorch(true)
        return true
    }

    override suspend fun stopRecording(): String? {
        recording?.stop()
        recording = null
        return finished?.await()
    }
}

@Composable
actual fun rememberCameraController(video: Boolean): CameraController {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val camera = remember(video) { AndroidCamera(context, owner, video) }
    DisposableEffect(camera) { onDispose { camera.cx.unbind() } }
    return camera
}

@Composable
actual fun CameraPreview(controller: CameraController, modifier: Modifier) {
    val cx = (controller as AndroidCamera).cx
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // A TextureView-backed preview so it follows Compose's clipping and fades.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = cx
            }
        },
        modifier = modifier,
    )
}
