package app.musicrant.ui.components

import app.musicrant.data.giphy.giphyIdFromUrl
import app.musicrant.feature.messaging.SaveGifSheet
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.FullscreenDialog
import androidx.compose.runtime.LaunchedEffect
import org.koin.compose.koinInject
import app.musicrant.core.media.MediaSaver
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

data class ViewerMedia(val url: String, val isVideo: Boolean, val isGif: Boolean = false)

/** An optional button along the bottom of the viewer, e.g. "Open album" for a song's cover. */
data class ViewerAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

// Past this share of the screen height, or this fling speed, a release dismisses.
private const val DISMISS_FRACTION = 0.15f
private const val DISMISS_VELOCITY = 1400f

/**
 * Fullscreen media viewer: swipe sideways between items, pinch/double-tap to zoom, and drag down
 * (or up) to dismiss.
 *
 * The drag follows the finger exactly, so a held finger holds the image where it is; the black
 * backdrop fades as it moves so the screen underneath shows through. On release it either
 * springs back or, past [DISMISS_FRACTION] of the height or a quick flick, carries on off screen.
 */
@Composable
fun FullscreenMediaViewer(
    items: List<ViewerMedia>,
    startIndex: Int,
    onDismiss: () -> Unit,
    action: ViewerAction? = null,
    /**
     * Show the save-to-device button. Off for view-once media, which is then also kept out of
     * the image caches so no copy stays on the phone after it's closed.
     */
    allowSave: Boolean = true,
) {
    if (items.isEmpty()) return
    val saver: MediaSaver = koinInject()
    FullscreenDialog(onDismissRequest = onDismiss) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val height = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }
            val scope = rememberCoroutineScope()
            // Plain state, written straight from the pointer handler, so the image moves in the
            // same frame as the finger; only the release is animated.
            var dragY by remember { mutableFloatStateOf(0f) }
            val progress = { (abs(dragY) / (height * 0.5f)).coerceIn(0f, 1f) }

            val dismiss = remember(height) {
                DismissDrag(
                    onDrag = { dy -> dragY += dy },
                    onRelease = { vy ->
                        scope.launch {
                            val far = abs(dragY) > height * DISMISS_FRACTION
                            // A flick counts only in the direction the image is already going.
                            val flung = abs(vy) > DISMISS_VELOCITY && (dragY == 0f || sign(vy) == sign(dragY))
                            if (far || flung) {
                                val dir = if (dragY != 0f) sign(dragY) else sign(vy)
                                animate(dragY, dir * height, animationSpec = tween(180)) { v, _ -> dragY = v }
                                onDismiss()
                            } else {
                                animate(dragY, 0f, initialVelocity = vy, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { v, _ -> dragY = v }
                            }
                        }
                    },
                )
            }

            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - progress() }.background(Color.Black))

            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    translationY = dragY
                    val s = 1f - 0.12f * progress()
                    scaleX = s
                    scaleY = s
                },
            ) { page ->
                val m = items[page]
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    if (m.isVideo) {
                        // Our player: its controls sit on the picture, and a vertical drag
                        // anywhere on it closes the viewer like a photo's does.
                        VideoPlayer(m.url, Modifier.fillMaxSize(), dismiss = dismiss)
                    } else {
                        ZoomableImage(m.url, isGif = m.isGif, dismiss = dismiss, cache = allowSave)
                    }
                }
            }

            val chrome = Modifier.graphicsLayer { alpha = 1f - progress() }
            TextButton(onClick = onDismiss, modifier = chrome.align(Alignment.TopStart).statusBarsPadding().padding(4.dp)) {
                AppIcon(AppIcons.Close, tint = Color.White, size = 28.dp)
            }
            // Save what's on screen to the phone's photo library.
            var saveStatus by remember { mutableStateOf<String?>(null) }
            var saving by remember { mutableStateOf(false) }
            var savingGif by remember { mutableStateOf<String?>(null) }
            // GIFs are Giphy's to host, not ours to hand out as files.
            if (allowSave && !items[pager.currentPage].isGif) {
                TextButton(
                    onClick = {
                        val m = items[pager.currentPage]
                        saving = true
                        scope.launch {
                            saveStatus = saver.save(m.url, m.isVideo) ?: if (m.isVideo) "Saved to your videos" else "Saved to your photos"
                            saving = false
                        }
                    },
                    enabled = !saving,
                    modifier = chrome.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp),
                ) { AppIcon(AppIcons.Download, tint = Color.White, size = 26.dp) }
            } else if (items[pager.currentPage].isGif && giphyIdFromUrl(items[pager.currentPage].url) != null) {
                // ...but they can go in the user's saved GIFs / lists, to send again later.
                TextButton(
                    onClick = { savingGif = items[pager.currentPage].url },
                    modifier = chrome.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp),
                ) { AppIcon(AppIcons.HeartBorder, tint = Color.White, size = 26.dp) }
            }
            savingGif?.let { url -> SaveGifSheet(url, onDismiss = { savingGif = null }) }
            saveStatus?.let { status ->
                LaunchedEffect(status) { kotlinx.coroutines.delay(2_000); saveStatus = null }
                Text(
                    status,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Row(
                chrome.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (items.size > 1) {
                    Text("${pager.currentPage + 1} / ${items.size}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                } else {
                    Box(Modifier)
                }
                action?.let { a ->
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .clickable { onDismiss(); a.onClick() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppIcon(a.icon, tint = Color.White, size = 18.dp)
                        Text(a.label, color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DragStrip(dismiss: DismissDrag, modifier: Modifier) {
    Box(
        modifier.fillMaxWidth().height(160.dp).pointerInput(dismiss) {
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
        },
    )
}

/**
 * For a single image that should open fullscreen on tap (avatars, banners): returns the opener
 * and hosts the viewer itself.
 */
@Composable
fun rememberImageViewer(): (String) -> Unit {
    var url by remember { mutableStateOf<String?>(null) }
    url?.let { FullscreenMediaViewer(listOf(ViewerMedia(it, isVideo = false)), startIndex = 0, onDismiss = { url = null }) }
    return remember { { u: String -> url = u } }
}
