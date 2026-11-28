package app.musicrant.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlin.math.abs

private const val MAX_SCALE = 6f
private const val DOUBLE_TAP_SCALE = 2.5f

/** Callbacks for the viewer's drag-to-dismiss, fed by whichever page is showing. */
class DismissDrag(
    val onDrag: (dy: Float) -> Unit,
    val onRelease: (velocityY: Float) -> Unit,
)

private enum class Mode { Undecided, Dismiss, Pan, Zoom, Pass }

/**
 * Full-screen image with pinch-to-zoom, bounded pan, double-tap to toggle, and drag-to-dismiss.
 *
 * One gesture handler decides what a touch is once it passes the slop: two fingers zoom, a
 * drag on a zoomed image pans it, a vertical drag at 1x goes to [dismiss], and a horizontal one
 * at 1x is left unconsumed so the pager behind it turns the page.
 */
@Composable
fun ZoomableImage(
    url: String,
    modifier: Modifier = Modifier,
    isGif: Boolean = false,
    dismiss: DismissDrag? = null,
    /** False keeps this image out of the memory and disk caches (view-once media). */
    cache: Boolean = true,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val viewportWidth = constraints.maxWidth.toFloat()
        val viewportHeight = constraints.maxHeight.toFloat()

        var scale by remember(url) { mutableStateOf(1f) }
        var offset by remember(url) { mutableStateOf(Offset.Zero) }

        // The pan can't go past the zoomed image's own overhang, or it would show black margin.
        fun clamp(candidate: Offset, atScale: Float): Offset {
            val maxX = (viewportWidth * (atScale - 1f) / 2f).coerceAtLeast(0f)
            val maxY = (viewportHeight * (atScale - 1f) / 2f).coerceAtLeast(0f)
            return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(url) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1f) 1f else DOUBLE_TAP_SCALE
                            offset = Offset.Zero
                        },
                    )
                }
                .pointerInput(url, dismiss) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        var mode = Mode.Undecided
                        var travelled = Offset.Zero
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2 && mode != Mode.Dismiss) {
                                mode = Mode.Zoom
                                val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                                scale = next
                                offset = if (next > 1f) clamp(offset + event.calculatePan(), next) else Offset.Zero
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val change = pressed.firstOrNull() ?: break
                            val delta = change.positionChange()
                            velocity.addPosition(change.uptimeMillis, change.position)
                            if (mode == Mode.Undecided) {
                                travelled += delta
                                if (travelled.getDistance() > viewConfiguration.touchSlop) {
                                    mode = when {
                                        scale > 1.01f -> Mode.Pan
                                        dismiss != null && abs(travelled.y) > abs(travelled.x) -> Mode.Dismiss
                                        else -> Mode.Pass
                                    }
                                }
                            }
                            when (mode) {
                                Mode.Pan -> { offset = clamp(offset + delta, scale); change.consume() }
                                Mode.Dismiss -> { dismiss?.onDrag?.invoke(delta.y); change.consume() }
                                else -> Unit
                            }
                        } while (event.changes.any { it.pressed })
                        if (mode == Mode.Dismiss) dismiss?.onRelease?.invoke(velocity.calculateVelocity().y)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val layer = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
            if (isGif) GifImage(url, contentDescription = null, contentScale = ContentScale.Fit, modifier = layer)
            else {
                val context = LocalPlatformContext.current
                val model: Any = if (cache) url else remember(url) {
                    ImageRequest.Builder(context).data(url)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .build()
                }
                AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Fit, modifier = layer)
            }
        }
    }
}
