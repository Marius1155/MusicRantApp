package app.musicrant.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.time.TimeSource

/**
 * Pull down from the top of the list to refresh; the spinner shows while [refreshing].
 *
 * On iOS a drag that scrolls the list up and runs into the top in one go never reached the
 * pull-to-refresh: once the list bounces past its top, the bounce takes the rest of the drag
 * itself. So the finger is also watched directly: after the list has hit its top during a drag,
 * pulling on far enough and letting go refreshes too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val isRefreshing by rememberUpdatedState(refreshing)
    val refresh by rememberUpdatedState(onRefresh)
    val threshold = with(LocalDensity.current) { 110.dp.toPx() }
    val tracker = remember { PullTracker() }
    // Both paths can fire for the same pull; only the first counts.
    val once: () -> Unit = remember {
        {
            val last = tracker.lastFired
            if (!isRefreshing && (last == null || last.elapsedNow().inWholeMilliseconds > 1500)) {
                tracker.lastFired = TimeSource.Monotonic.markNow()
                refresh()
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = once,
        modifier = modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    tracker.atTop = false
                    var pulled = 0f
                    var lastY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        // Only the part of the drag after the list reached its top counts.
                        if (tracker.atTop) pulled = (pulled + dy).coerceAtLeast(0f)
                    }
                    if (tracker.atTop && pulled >= threshold) once()
                    tracker.atTop = false
                }
            }
            .nestedScroll(tracker),
        content = content,
    )
}

/** Notices, during a drag, the moment the list can't scroll up any further. */
private class PullTracker : NestedScrollConnection {
    var atTop = false
    var lastFired: TimeSource.Monotonic.ValueTimeMark? = null

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (available.y > 0f) atTop = true
            else if (consumed.y < 0f) atTop = false
        }
        return Offset.Zero
    }
}
