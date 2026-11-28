package app.musicrant.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Universal interactive back gesture (iOS-style): start a drag from the left edge and the
 * whole page follows your finger to the right. Release past ~30% of the width (or a flick)
 * and the page slides off and [onBack] fires; otherwise it springs back. Applied to pushed
 * screens (detail, reviews, composer, profile, chat, …).
 */
fun Modifier.swipeBack(enabled: Boolean = true, onBack: () -> Unit): Modifier = composed {
    if (!enabled) return@composed this

    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val edgePx = with(LocalDensity.current) { 24.dp.toPx() }
    var fromEdge by remember { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(0f) }

    this
        .onSizeChanged { widthPx = it.width.toFloat() }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { offset -> fromEdge = offset.x <= edgePx },
                onHorizontalDrag = { change, delta ->
                    if (fromEdge) {
                        change.consume()
                        val max = if (widthPx > 0f) widthPx else Float.MAX_VALUE
                        scope.launch { offsetX.snapTo((offsetX.value + delta).coerceIn(0f, max)) }
                    }
                },
                onDragEnd = {
                    if (fromEdge) {
                        fromEdge = false
                        val threshold = if (widthPx > 0f) widthPx * 0.3f else Float.MAX_VALUE
                        if (offsetX.value >= threshold) {
                            scope.launch {
                                offsetX.animateTo(widthPx, tween(220))
                                onBack()
                            }
                        } else {
                            scope.launch { offsetX.animateTo(0f, tween(220)) }
                        }
                    }
                },
                onDragCancel = {
                    fromEdge = false
                    scope.launch { offsetX.animateTo(0f, tween(220)) }
                },
            )
        }
        .graphicsLayer { translationX = offsetX.value }
}
