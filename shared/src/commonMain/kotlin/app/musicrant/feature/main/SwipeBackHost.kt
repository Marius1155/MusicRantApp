package app.musicrant.feature.main

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.musicrant.ui.theme.LocalIsTopScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val PARALLAX = 0.30f          // how far the back screen sits to the left, as a fraction of width
private const val COMMIT_FRACTION = 0.25f   // release past this fraction of the width to go back
private const val FLING_DP_PER_S = 500f     // ...or flick right at least this fast
private const val SCRIM_ALPHA = 0.25f

/**
 * iOS-style interactive back navigation. Renders [current] on top and [below] beneath it; an
 * edge drag from the left slides the top screen off to the right while the bottom screen
 * follows with a parallax + dimming, exactly like UINavigationController. Both screens keep
 * their state (SaveableStateHolder + the retained ViewModels), so nothing reloads mid-swipe.
 */
/**
 * Set to true by a screen whose own gestures must not be taken for a back swipe (Profile
 * Studio while dragging pieces). The host stops claiming edge drags while it is true.
 */
val LocalSwipeBackSuppressed = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableState<Boolean>> { mutableStateOf(false) }

@Composable
fun SwipeBackHost(
    current: MainDestination,
    below: MainDestination?,
    onBack: () -> Unit,
    content: @Composable (MainDestination) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stateHolder = rememberSaveableStateHolder()
    // Finger tracking is synchronous (dragX); the Animatable only runs the settle on release,
    // seeded from the exact release position so there's never a jump.
    val settle = remember { Animatable(0f) }
    var dragX by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(0f) }
    // Generous start zone: not just the very edge — a bit inward still triggers the back swipe.
    // In a chat, a swipe-to-reply started this close to the left edge goes back instead.
    val edgePx = with(LocalDensity.current) { 64.dp.toPx() }
    val suppressed = remember { mutableStateOf(false) }
    // Profile Studio is excluded outright (a stray swipe there threw away edits).
    val canBack = below != null && !suppressed.value && current != MainDestination.ProfileStudio

    // 0 = top fully shown, 1 = top swiped away. Live finger value while dragging, else the settle.
    val progress = { if (dragging) (if (widthPx > 0f) (dragX / widthPx).coerceIn(0f, 1f) else 0f) else settle.value }

    // Past COMMIT_FRACTION, or flung right faster than FLING_DP_PER_S, goes back; a fling
    // leftward always cancels. The settle starts from exactly where the finger let go.
    val flingPx = with(LocalDensity.current) { FLING_DP_PER_S.dp.toPx() }
    fun release(velocityX: Float, cancelled: Boolean = false) {
        val p = if (widthPx > 0f) (dragX / widthPx).coerceIn(0f, 1f) else 0f
        val commit = !cancelled && velocityX > -flingPx && (p >= COMMIT_FRACTION || velocityX > flingPx)
        scope.launch {
            settle.snapTo(p)      // hand off from finger to settle at the same spot
            dragging = false      // now read from settle (identical value, no flicker)
            if (commit) {
                settle.animateTo(1f, tween(((1f - p) * 280).toInt().coerceIn(90, 250), easing = LinearOutSlowInEasing))
                onBack()
                settle.snapTo(0f)
            } else {
                settle.animateTo(0f, tween((p * 280).toInt().coerceIn(90, 250), easing = LinearOutSlowInEasing))
            }
        }
    }

    // A push or a committed pop changes `current`; reset so the new top sits centered.
    LaunchedEffect(current) { settle.snapTo(0f); dragX = 0f; dragging = false }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.toFloat() }
            .then(
                if (canBack) Modifier.pointerInput(current) {
                    // Runs on the Initial pass, i.e. before the screen's own gestures see the
                    // touch. Once a drag from the left edge goes rightward we consume it, so a
                    // chat's swipe-to-reply / time reveal or a carousel can't take it over.
                    // Anything else (vertical, leftward, not from the edge) is left untouched.
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (down.position.x > edgePx) return@awaitEachGesture
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var dx = 0f
                        var dy = 0f
                        var claimed = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (claimed) {
                                    change.consume()
                                    release(tracker.calculateVelocity().x)
                                }
                                return@awaitEachGesture
                            }
                            val delta = change.positionChange()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!claimed) {
                                dx += delta.x
                                dy += delta.y
                                if (abs(dx) < slop && abs(dy) < slop) continue
                                // Mostly sideways and to the right: it's a back swipe. Otherwise not ours.
                                if (dx <= 0f || abs(dx) < abs(dy)) return@awaitEachGesture
                                claimed = true
                                dragging = true
                                dragX = 0f
                            } else {
                                val max = if (widthPx > 0f) widthPx else Float.MAX_VALUE
                                dragX = (dragX + delta.x).coerceIn(0f, max)
                            }
                            change.consume()
                        }
                        // The pointer vanished (e.g. system gesture took over): glide back.
                        if (claimed) release(0f, cancelled = true)
                    }
                } else Modifier,
            ),
    ) {
        // Previous screen (parallax + dimming scrim). Off-screen and covered at rest.
        below?.let { prev ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = -(1f - progress()) * widthPx * PARALLAX }
                    // At rest the screen on top covers this one completely. It stays composed
                    // (so a swipe starts instantly) but is not drawn until one begins.
                    .drawWithContent { if (progress() > 0f) drawContent() }
                    .background(MaterialTheme.colorScheme.background),
            ) {
                stateHolder.SaveableStateProvider(prev.toString()) {
                    CompositionLocalProvider(LocalIsTopScreen provides false) { content(prev) }
                }
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = (1f - progress()) * SCRIM_ALPHA }
                        .background(Color.Black),
                )
            }
            // Soft shadow trailing the top screen's left edge.
            Box(
                Modifier.fillMaxHeight().width(12.dp)
                    .graphicsLayer { translationX = progress() * widthPx - 12.dp.toPx() }
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)))),
            )
        }

        // Current screen, tracking the finger.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = progress() * widthPx }
                .background(MaterialTheme.colorScheme.background),
        ) {
            stateHolder.SaveableStateProvider(current.toString()) {
                CompositionLocalProvider(LocalIsTopScreen provides true, LocalSwipeBackSuppressed provides suppressed) { content(current) }
            }
        }
    }
}
