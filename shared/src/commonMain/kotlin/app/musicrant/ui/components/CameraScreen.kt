package app.musicrant.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.CameraController
import app.musicrant.core.platform.CameraPreview
import app.musicrant.core.platform.FullscreenDialog
import app.musicrant.core.platform.cameraAvailable
import app.musicrant.core.platform.ensureCameraPermission
import app.musicrant.core.platform.rememberCameraController
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/** What the camera produced: an upright JPEG, or a recorded clip on disk (the caller owns it). */
sealed interface CameraResult {
    class Photo(val bytes: ByteArray) : CameraResult
    class Video(val path: String) : CameraResult
}

/** Longest clip the camera records; matches the server's cap for posts and messages. */
const val MAX_VIDEO_MS = 60_000L

// Held this long, a press on the shutter becomes a recording instead of a photo.
private const val HOLD_MS = 280L

/**
 * The in-app camera, full screen: tap the shutter for a photo, press and hold to record a video
 * (up to [maxVideoMs]; a ring around the shutter fills as it runs), flip between cameras, flash.
 * [allowVideo] false = photos only (profile pictures and the like). [onResult] null = closed.
 */
@Composable
fun CameraScreen(allowVideo: Boolean, onResult: (CameraResult?) -> Unit, maxVideoMs: Long = MAX_VIDEO_MS) {
    var permission by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { permission = cameraAvailable() && ensureCameraPermission(withMic = allowVideo) }

    FullscreenDialog(onDismissRequest = { onResult(null) }) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (permission) {
                null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                false -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppIcon(AppIcons.Camera, tint = Color.White, size = 36.dp)
                    Text(
                        if (cameraAvailable()) "Camera access is off. Allow it for MusicRANT in Settings."
                        else "This device has no camera.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    TextButton(onClick = { onResult(null) }) { Text("Close", color = Color.White) }
                }
                true -> CameraContent(allowVideo, maxVideoMs, onResult)
            }
        }
    }
}

@Composable
private fun CameraContent(allowVideo: Boolean, maxVideoMs: Long, onResult: (CameraResult?) -> Unit) {
    val camera = rememberCameraController(video = allowVideo)
    val scope = rememberCoroutineScope()
    val deliver by rememberUpdatedState(onResult)
    var busy by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    // A white blink when a photo is taken.
    val blink = remember { Animatable(0f) }

    // Ends a recording exactly once, whichever comes first: the finger lifting or the limit.
    var finishing by remember { mutableStateOf(false) }
    fun finishRecording() {
        if (finishing) return
        finishing = true
        busy = true
        scope.launch {
            val path = camera.stopRecording()
            busy = false
            finishing = false
            if (path != null) deliver(CameraResult.Video(path))
        }
    }

    LaunchedEffect(camera.isRecording) {
        if (!camera.isRecording) { elapsed = 0L; return@LaunchedEffect }
        val start = TimeSource.Monotonic.markNow()
        while (camera.isRecording) {
            elapsed = start.elapsedNow().inWholeMilliseconds
            if (elapsed >= maxVideoMs) { finishRecording(); break }
            delay(50)
        }
    }

    Box(Modifier.fillMaxSize()) {
        CameraPreview(camera, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = blink.value }.background(Color.White))

        // Top: close, recording time, flash.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIcon(AppIcons.Close, enabled = !camera.isRecording) { deliver(null) }
            Spacer(Modifier.weight(1f))
            if (camera.isRecording) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFE53935)).padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                    Text(
                        "${formatClock(elapsed)} / ${formatClock(maxVideoMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            RoundIcon(if (camera.flashOn) AppIcons.FlashOn else AppIcons.FlashOff) { camera.toggleFlash() }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!camera.isRecording) {
                Text(
                    if (allowVideo) "Tap for a photo · hold for a video" else "Tap to take a photo",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(48.dp))
                Spacer(Modifier.weight(1f))
                Shutter(
                    recording = camera.isRecording,
                    progress = (elapsed.toFloat() / maxVideoMs).coerceIn(0f, 1f),
                    enabled = !busy && camera.isReady,
                    onTap = {
                        busy = true
                        scope.launch {
                            blink.snapTo(0.8f)
                            launch { blink.animateTo(0f, tween(250)) }
                            val bytes = camera.takePhoto()
                            busy = false
                            if (bytes != null) deliver(CameraResult.Photo(bytes))
                        }
                    },
                    onHoldStart = if (allowVideo) ({ camera.startRecording(maxVideoMs) }) else null,
                    onHoldEnd = { if (camera.isRecording) finishRecording() },
                )
                Spacer(Modifier.weight(1f))
                RoundIcon(AppIcons.FlipCamera, size = 48.dp, enabled = !camera.isRecording) { camera.flip() }
            }
        }
        if (busy && !camera.isRecording) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        }
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, tint = Color.White, size = size * 0.55f) }
}

/**
 * The shutter: a white ring and disc. A quick tap takes a photo; held past [HOLD_MS] it starts
 * recording, grows, turns its centre into a red stop square and fills an accent ring with the
 * time used; lifting the finger stops.
 */
@Composable
private fun Shutter(
    recording: Boolean,
    progress: Float,
    enabled: Boolean,
    onTap: () -> Unit,
    onHoldStart: (() -> Boolean)?,
    onHoldEnd: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val outer by animateDpAsState(if (recording) 100.dp else 80.dp, tween(180), label = "shutter")
    val inner by animateDpAsState(if (recording) 30.dp else 64.dp, tween(180), label = "inner")
    val tap by rememberUpdatedState(onTap)
    val holdStart by rememberUpdatedState(onHoldStart)
    val holdEnd by rememberUpdatedState(onHoldEnd)

    Box(
        Modifier.size(100.dp).pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown()
                // Up before the hold time: a photo. Still down: start recording and wait for the lift.
                val up = withTimeoutOrNull(HOLD_MS) { waitForUpOrCancellation() }
                if (up != null) { tap(); return@awaitEachGesture }
                val start = holdStart
                if (start == null) {
                    // Photo-only camera: a long press is still just a photo.
                    waitForUpOrCancellation()
                    tap()
                    return@awaitEachGesture
                }
                if (!start()) return@awaitEachGesture
                waitForUpOrCancellation()
                holdEnd()
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(outer)) {
            val stroke = 5.dp.toPx()
            drawCircle(Color.White.copy(alpha = if (recording) 0.35f else 1f), radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            if (recording) {
                drawArc(
                    accent, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(inner).clip(if (recording) RoundedCornerShape(8.dp) else CircleShape)
                .background(if (recording) Color(0xFFE53935) else Color.White),
        )
    }
}
