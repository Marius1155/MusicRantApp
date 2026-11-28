package app.musicrant.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readValue
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureDevicePositionBack
import platform.AVFoundation.AVCaptureDevicePositionFront
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInWideAngleCamera
import platform.AVFoundation.AVCaptureFileOutput
import platform.AVFoundation.AVCaptureFileOutputRecordingDelegateProtocol
import platform.AVFoundation.AVCaptureFlashModeOff
import platform.AVFoundation.AVCaptureFlashModeOn
import platform.AVFoundation.AVCaptureInput
import platform.AVFoundation.AVCaptureMovieFileOutput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPreset1280x720
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeJPEG
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.defaultDeviceWithDeviceType
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.hasTorch
import platform.AVFoundation.isTorchModeSupported
import platform.AVFoundation.requestAccessForMediaType
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRectZero
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.random.Random

private suspend fun requestAccess(mediaType: String?): Boolean {
    return when (AVCaptureDevice.authorizationStatusForMediaType(mediaType)) {
        AVAuthorizationStatusAuthorized -> true
        AVAuthorizationStatusNotDetermined -> suspendCancellableCoroutine { cont ->
            AVCaptureDevice.requestAccessForMediaType(mediaType) { granted ->
                dispatch_async(dispatch_get_main_queue()) { cont.resume(granted) }
            }
        }
        else -> false
    }
}

actual suspend fun ensureCameraPermission(withMic: Boolean): Boolean {
    val camera = requestAccess(AVMediaTypeVideo)
    if (camera && withMic) requestAccess(AVMediaTypeAudio) // videos record silently without it
    return camera
}

// Capture delegates are held weakly by AVFoundation; keep each alive until it has fired.
private val retained = mutableSetOf<NSObject>()

private class PhotoDelegate(val onDone: (ByteArray?) -> Unit) : NSObject(), AVCapturePhotoCaptureDelegateProtocol {
    @OptIn(ExperimentalForeignApi::class)
    override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        retained.remove(this)
        val data = if (error == null) didFinishProcessingPhoto.fileDataRepresentation() else null
        val bytes = data?.let { d ->
            ByteArray(d.length.toInt()).also { out -> if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), d.bytes, d.length) } }
        }
        onDone(bytes)
    }
}

private class RecordingDelegate(val onDone: (String?) -> Unit) : NSObject(), AVCaptureFileOutputRecordingDelegateProtocol {
    override fun captureOutput(
        output: AVCaptureFileOutput,
        didFinishRecordingToOutputFileAtURL: NSURL,
        fromConnections: List<*>,
        error: NSError?,
    ) {
        retained.remove(this)
        // Reaching maxRecordedDuration reports an "error", but the file is complete.
        val path = didFinishRecordingToOutputFileAtURL.path
        onDone(path?.takeIf { NSFileManager.defaultManager.fileExistsAtPath(it) })
    }
}

@OptIn(ExperimentalForeignApi::class)
private class IosCamera(private val video: Boolean) : CameraController {
    val session = AVCaptureSession()
    private val photoOutput = AVCapturePhotoOutput()
    private val movieOutput = AVCaptureMovieFileOutput()
    private var videoInput: AVCaptureDeviceInput? = null

    override var isFront by mutableStateOf(false)
    override var flashOn by mutableStateOf(false)
    override var isRecording by mutableStateOf(false)
    override var isReady by mutableStateOf(false)
    private var finished: CompletableDeferred<String?>? = null

    init {
        session.beginConfiguration()
        session.sessionPreset = if (video) AVCaptureSessionPreset1280x720 else AVCaptureSessionPresetPhoto
        attachCamera(AVCaptureDevicePositionBack)
        if (video) {
            AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeAudio)?.let { mic ->
                AVCaptureDeviceInput.deviceInputWithDevice(mic, null)?.let { if (session.canAddInput(it)) session.addInput(it) }
            }
        }
        if (session.canAddOutput(photoOutput)) session.addOutput(photoOutput)
        if (video && session.canAddOutput(movieOutput)) session.addOutput(movieOutput)
        session.commitConfiguration()
        isReady = videoInput != null
    }

    private fun attachCamera(position: Long) {
        videoInput?.let { session.removeInput(it as AVCaptureInput) }
        val device = AVCaptureDevice.defaultDeviceWithDeviceType(AVCaptureDeviceTypeBuiltInWideAngleCamera, AVMediaTypeVideo, position)
        val input = device?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, null) }
        if (input != null && session.canAddInput(input)) {
            session.addInput(input)
            videoInput = input
        }
        // Portrait app: record and shoot upright. Selfies are mirrored so the photo/clip matches
        // the preview (which AVFoundation mirrors for the front camera by itself).
        val front = position == AVCaptureDevicePositionFront
        listOf(photoOutput, movieOutput).forEach { out ->
            (out.connectionWithMediaType(AVMediaTypeVideo) as? AVCaptureConnection)?.let { c ->
                if (c.isVideoOrientationSupported()) c.videoOrientation = AVCaptureVideoOrientationPortrait
                if (c.isVideoMirroringSupported()) {
                    c.automaticallyAdjustsVideoMirroring = false
                    c.videoMirrored = front
                }
            }
        }
    }

    fun start() = dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.startRunning() }
    fun stop() = dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.stopRunning() }

    override fun flip() {
        if (isRecording) return
        isFront = !isFront
        session.beginConfiguration()
        attachCamera(if (isFront) AVCaptureDevicePositionFront else AVCaptureDevicePositionBack)
        session.commitConfiguration()
    }

    override fun toggleFlash() {
        flashOn = !flashOn
        if (isRecording) setTorch(flashOn)
    }

    private fun setTorch(on: Boolean) {
        val device = videoInput?.device ?: return
        if (!device.hasTorch) return
        if (device.lockForConfiguration(null)) {
            val mode = if (on) AVCaptureTorchModeOn else AVCaptureTorchModeOff
            if (device.isTorchModeSupported(mode)) device.torchMode = mode
            device.unlockForConfiguration()
        }
    }

    override suspend fun takePhoto(): ByteArray? = suspendCancellableCoroutine { cont ->
        val settings = AVCapturePhotoSettings.photoSettingsWithFormat(mapOf<Any?, Any?>(AVVideoCodecKey to AVVideoCodecTypeJPEG))
        if (photoOutput.supportedFlashModes.contains(AVCaptureFlashModeOn)) {
            settings.flashMode = if (flashOn) AVCaptureFlashModeOn else AVCaptureFlashModeOff
        }
        val delegate = PhotoDelegate { bytes -> if (cont.isActive) cont.resume(bytes) }
        retained.add(delegate)
        photoOutput.capturePhotoWithSettings(settings, delegate)
    }

    override fun startRecording(maxMs: Long): Boolean {
        if (!video || isRecording || !session.outputs.contains(movieOutput)) return false
        movieOutput.maxRecordedDuration = CMTimeMakeWithSeconds(maxMs / 1000.0, 600)
        (movieOutput.connectionWithMediaType(AVMediaTypeVideo) as? AVCaptureConnection)?.let { c ->
            if (c.isVideoOrientationSupported()) c.videoOrientation = AVCaptureVideoOrientationPortrait
        }
        val done = CompletableDeferred<String?>()
        finished = done
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + "rec_${Random.nextLong().toULong()}.mov")
        val delegate = RecordingDelegate { path ->
            dispatch_async(dispatch_get_main_queue()) {
                isRecording = false
                setTorch(false)
                done.complete(path)
            }
        }
        retained.add(delegate)
        movieOutput.startRecordingToOutputFileURL(url, delegate)
        isRecording = true
        if (flashOn) setTorch(true)
        return true
    }

    override suspend fun stopRecording(): String? {
        if (movieOutput.isRecording()) movieOutput.stopRecording()
        return finished?.await()
    }
}

@Composable
actual fun rememberCameraController(video: Boolean): CameraController {
    val camera = remember(video) { IosCamera(video) }
    DisposableEffect(camera) {
        camera.start()
        onDispose { camera.stop() }
    }
    return camera
}

@OptIn(ExperimentalForeignApi::class)
private class PreviewLayerView(session: AVCaptureSession) : UIView(frame = CGRectZero.readValue()) {
    private val preview = AVCaptureVideoPreviewLayer(session = session).also {
        it.videoGravity = AVLayerVideoGravityResizeAspectFill
    }

    init {
        backgroundColor = UIColor.blackColor
        layer.addSublayer(preview)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        preview.frame = bounds
        CATransaction.commit()
    }
}

@Composable
actual fun CameraPreview(controller: CameraController, modifier: Modifier) {
    val session = (controller as IosCamera).session
    UIKitView(
        factory = { PreviewLayerView(session) },
        modifier = modifier,
        properties = UIKitInteropProperties(interactionMode = null),
    )
}
