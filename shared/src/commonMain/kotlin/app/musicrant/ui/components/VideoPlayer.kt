package app.musicrant.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.produceState
import app.musicrant.core.platform.VideoEngine
import app.musicrant.data.media.MediaAccess
import org.koin.compose.koinInject
import app.musicrant.core.platform.VideoSurface
import app.musicrant.core.platform.rememberVideoEngine
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedLabel(s: Float) = (if (s % 1f == 0f) s.toInt().toString() else s.toString()) + "×"
private const val SKIP_MS = 10_000L
private const val HIDE_AFTER_MS = 2_600L

/** "1:05" / "12:40" / "1:02:03". */
internal fun formatClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000).toInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val ss = s.toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$ss" else "$m:$ss"
}

/**
 * The app's video player: the picture, and over it our own controls — play/pause in the middle
 * flanked by back/forward 10 seconds, a scrubbable timeline along the bottom with the times, and
 * a playback-speed button. Tap anywhere to show/hide them; they hide themselves while playing.
 * [dismiss], when given (the fullscreen viewer), turns a vertical drag into drag-to-close.
 */
@Composable
fun VideoPlayer(
    source: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    loop: Boolean = true,
    dismiss: DismissDrag? = null,
) {
    // DM videos are only served with the CloudFront cookies the image loader also uses;
    // get them (fresh) before the player makes its first request.
    val access: MediaAccess = koinInject()
    val headers by produceState<Map<String, String>?>(null, source) {
        value = if (source.startsWith("http")) {
            access.refresh()
            val host = source.substringAfter("://").substringBefore('/').substringBefore(':')
            access.cookieHeaderFor(host).takeIf { it.isNotEmpty() }?.let { mapOf("Cookie" to it) } ?: emptyMap()
        } else emptyMap()
    }
    val h = headers
    if (h == null) {
        Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(40.dp), color = Color.White, strokeWidth = 3.dp)
        }
        return
    }
    VideoPlayerContent(rememberVideoEngine(source, autoPlay, loop, h), modifier, dismiss)
}

@Composable
private fun VideoPlayerContent(engine: VideoEngine, modifier: Modifier, dismiss: DismissDrag?) {
    var visible by remember { mutableStateOf(true) }
    // Bumped on every interaction so the auto-hide countdown restarts.
    var poke by remember { mutableIntStateOf(0) }
    LaunchedEffect(visible, engine.isPlaying, poke) {
        if (visible && engine.isPlaying) {
            delay(HIDE_AFTER_MS)
            visible = false
        }
    }
    fun touch() { visible = true; poke++ }

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        // Always attached: Android's player only works out the picture's size once it has a
        // surface to draw on, so waiting for the size first left it black (sound only).
        val aspect = engine.aspect
        VideoSurface(
            engine,
            if (aspect > 0f) Modifier.fillMaxSize().wrapContentSize().aspectRatio(aspect) else Modifier.fillMaxSize(),
        )

        // Gesture layer over the picture: tap toggles the controls, a vertical drag dismisses.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { if (visible) visible = false else touch() }) }
                .then(
                    if (dismiss != null) Modifier.pointerInput(dismiss) {
                        val tracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onDragEnd = { dismiss.onRelease(tracker.calculateVelocity().y) },
                            onDragCancel = { dismiss.onRelease(0f) },
                        ) { change, dy ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            change.consume()
                            dismiss.onDrag(dy)
                        }
                    } else Modifier,
                ),
        )

        if (engine.isBuffering && !engine.isPlaying && engine.durationMs == 0L) {
            CircularProgressIndicator(Modifier.size(40.dp), color = Color.White, strokeWidth = 3.dp)
        }

        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                // Soft shade so white controls read on bright footage.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.25f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.55f),
                        ),
                    ),
                )
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    SkipButton(forward = false) {
                        engine.seekTo((engine.positionMs - SKIP_MS).coerceAtLeast(0)); touch()
                    }
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                            .clickable { if (engine.isPlaying) engine.pause() else engine.play(); touch() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (engine.isBuffering && engine.isPlaying) {
                            CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp)
                        } else {
                            AppIcon(if (engine.isPlaying) AppIcons.Pause else AppIcons.Play, tint = Color.White, size = 40.dp)
                        }
                    }
                    SkipButton(forward = true) {
                        val d = engine.durationMs
                        engine.seekTo(if (d > 0) (engine.positionMs + SKIP_MS).coerceAtMost(d) else engine.positionMs + SKIP_MS)
                        touch()
                    }
                }
                BottomBar(engine, onInteract = ::touch, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun SkipButton(forward: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(50.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // The circular arrow, mirrored for "forward", with the 10 inside it.
        AppIcon(
            AppIcons.Replay,
            tint = Color.White,
            size = 34.dp,
            modifier = Modifier.graphicsLayer { scaleX = if (forward) -1f else 1f },
        )
        Text(
            "10",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun BottomBar(engine: VideoEngine, onInteract: () -> Unit, modifier: Modifier) {
    // While the thumb is held, show where it is rather than where playback is.
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val duration = engine.durationMs
    val fraction = scrubbing ?: if (duration > 0) (engine.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shownMs = scrubbing?.let { (it * duration).toLong() } ?: engine.positionMs

    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TimeLabel(formatClock(shownMs))
        Scrubber(
            fraction = fraction,
            enabled = duration > 0,
            onScrub = { f -> scrubbing = f; onInteract() },
            onSeek = { f -> engine.seekTo((f * duration).toLong()) },
            onRelease = { scrubbing = null },
            modifier = Modifier.weight(1f),
        )
        TimeLabel(formatClock(duration))
        // Speed: tap for the list, pick one.
        val speed = engine.speed
        Box {
            var open by remember { mutableStateOf(false) }
            Text(
                speedLabel(speed),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))
                    .clickable { open = true; onInteract() }
                    .widthIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 5.dp),
            )
            AppMenu(expanded = open, onDismiss = { open = false }) {
                SPEEDS.forEach { s ->
                    AppMenuItem(
                        if (s == 1f) "Normal" else speedLabel(s),
                        icon = AppIcons.Speed,
                        onClick = { engine.changeSpeed(s); open = false; onInteract() },
                        trailing = if (s == speed) ({ AppIcon(AppIcons.Check, size = 18.dp, tint = MaterialTheme.colorScheme.primary) }) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeLabel(text: String) {
    Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
}

/**
 * The timeline: tap to jump, drag to scrub. Seeks while dragging too, but at most every
 * 120ms, so the picture follows the thumb without flooding the decoder.
 */
@Composable
internal fun Scrubber(
    fraction: Float,
    enabled: Boolean,
    onScrub: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    thumb: Dp = 14.dp,
) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier.height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { p ->
                    val f = (p.x / size.width).coerceIn(0f, 1f)
                    onScrub(f); onSeek(f); onRelease()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var last = TimeSource.Monotonic.markNow()
                var f = 0f
                detectHorizontalDragGestures(
                    onDragStart = { p -> f = (p.x / size.width).coerceIn(0f, 1f); onScrub(f) },
                    onDragEnd = { onSeek(f); onRelease() },
                    onDragCancel = { onRelease() },
                ) { change, _ ->
                    change.consume()
                    f = (change.position.x / size.width).coerceIn(0f, 1f)
                    onScrub(f)
                    if (last.elapsedNow().inWholeMilliseconds >= 120) { onSeek(f); last = TimeSource.Monotonic.markNow() }
                }
            },
    ) {
        val h = 4.dp.toPx()
        val y = size.height / 2
        val r = CornerRadius(h / 2)
        drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(0f, y - h / 2), Size(size.width, h), r)
        drawRoundRect(accent, Offset(0f, y - h / 2), Size(size.width * fraction, h), r)
        drawCircle(Color.White, thumb.toPx() / 2, Offset(size.width * fraction, y))
    }
}

