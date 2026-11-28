package app.musicrant.ui.components

import app.musicrant.core.media.UPLOAD_BITRATE
import app.musicrant.core.media.UPLOAD_MAX_SIDE
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.CropRect
import app.musicrant.core.platform.CropSource
import app.musicrant.core.platform.FullscreenDialog
import app.musicrant.core.platform.VideoInfo
import app.musicrant.core.platform.VideoSurface
import app.musicrant.core.platform.exportVideo
import app.musicrant.core.platform.loadCropSource
import app.musicrant.core.platform.rememberVideoEngine
import app.musicrant.core.platform.videoFrameJpeg
import app.musicrant.core.platform.videoInfo
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Shortest clip the trimmer allows.
private const val MIN_CLIP_MS = 1_000L
private const val FILMSTRIP_FRAMES = 8

/**
 * Edit a clip before it's posted: trim it (a filmstrip with a start and an end handle, the
 * selection draggable as a whole, at most [maxDurationMs]) and crop it (the photo cropper, over
 * a frame of the clip, with the same shapes plus freeform). Done re-encodes on the device only if
 * something changed and hands back the new file's path.
 */
@Composable
fun VideoEditorDialog(path: String, onCancel: () -> Unit, onDone: (String) -> Unit, maxDurationMs: Long = MAX_VIDEO_MS) {
    val info by produceState<VideoInfo?>(null, path) { value = videoInfo(path) }
    FullscreenDialog(onDismissRequest = onCancel) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val i = info
            if (i == null || i.durationMs <= 0) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            } else {
                Editor(path, i, maxDurationMs, onCancel, onDone)
            }
        }
    }
}

private enum class Tab { Trim, Crop }

@Composable
private fun Editor(path: String, info: VideoInfo, maxMs: Long, onCancel: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.Trim) }
    var start by remember { mutableLongStateOf(0L) }
    var end by remember { mutableLongStateOf(minOf(info.durationMs, maxMs)) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val tooLong = info.durationMs > maxMs

    // A still of the clip to frame the crop on (upright, like the displayed video).
    val still by produceState<CropSource?>(null, path) {
        value = videoFrameJpeg(path, 0, 1280)?.let { loadCropSource(it) }
    }
    val cropState = still?.let { rememberCropState(it.width, it.height, CropSpec.Video) }

    /** The crop in the video's own pixels; null = whole frame (nothing to crop). */
    fun cropInVideo(): CropRect? {
        val s = still ?: return null
        val st = cropState ?: return null
        if (!st.geo.ready) return null
        val r = st.geo.cropRect()
        val sx = info.width.toFloat() / s.width
        val sy = info.height.toFloat() / s.height
        val left = (r.left * sx).roundToInt().coerceIn(0, info.width - 2)
        val top = (r.top * sy).roundToInt().coerceIn(0, info.height - 2)
        val w = (r.width * sx).roundToInt().coerceIn(2, info.width - left)
        val h = (r.height * sy).roundToInt().coerceIn(2, info.height - top)
        val whole = left <= 2 && top <= 2 && w >= info.width - 4 && h >= info.height - 4
        return if (whole) null else CropRect(left, top, w, h)
    }

    Column(Modifier.fillMaxSize()) {
        CropTopBar(
            title = "Edit video",
            onCancel = onCancel,
            busy = saving,
            doneEnabled = true,
            onDone = {
                val crop = cropInVideo()
                val trimmed = start > 0 || end < info.durationMs
                if (!trimmed && crop == null) { onDone(path); return@CropTopBar }
                saving = true
                error = null
                scope.launch {
                    // At upload settings: the edit only ever gets uploaded, and this way the
                    // upload doesn't re-encode it a second time.
                    val out = exportVideo(path, start, end, crop, maxSide = UPLOAD_MAX_SIDE, bitrate = UPLOAD_BITRATE)
                    saving = false
                    if (out != null) onDone(out) else error = "Couldn't save the edit on this device. Try again."
                }
            },
        )

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                Tab.Trim -> TrimPreview(path, info, start, end, cropInVideo())
                Tab.Crop -> {
                    val s = still
                    if (s != null && cropState != null) {
                        Column(Modifier.fillMaxSize()) {
                            CropArea(s.bitmap, cropState, circle = false, modifier = Modifier.fillMaxWidth().weight(1f))
                            CropChoices(CropSpec.Video, cropState)
                        }
                    } else {
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                    }
                }
            }
        }

        if (tab == Tab.Trim) {
            Trimmer(
                path = path,
                durationMs = info.durationMs,
                maxMs = maxMs,
                start = start,
                end = end,
                onChange = { s, e -> start = s; end = e },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
            Text(
                "${formatClock(start)} – ${formatClock(end)} · ${formatClock(end - start)} selected" +
                    if (tooLong) " · max ${formatClock(maxMs)}" else "",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        error?.let {
            Text(it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall,
                 modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            TabPill("Trim", AppIcons.ContentCut, tab == Tab.Trim) { tab = Tab.Trim }
            TabPill("Crop", AppIcons.Crop, tab == Tab.Crop) { tab = Tab.Crop }
        }
    }
}

@Composable
private fun TabPill(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AppIcon(icon, size = 18.dp, tint = if (selected) Color.Black else Color.White)
        Text(label, color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * The clip playing on a loop between the trim points, with the crop shown as a clear window in
 * a dimmed frame. Tap to pause/play.
 */
@Composable
private fun TrimPreview(path: String, info: VideoInfo, start: Long, end: Long, crop: CropRect?) {
    val engine = rememberVideoEngine(path, autoPlay = true, loop = false)
    // Keep playback inside the selection: jump back to the start at the end, and when the
    // start handle moves.
    LaunchedEffect(start) { engine.seekTo(start) }
    LaunchedEffect(engine, start, end) {
        while (true) {
            if (engine.positionMs >= end || engine.positionMs < start - 250) {
                engine.seekTo(start)
                if (!engine.isPlaying) engine.play()
            }
            delay(60)
        }
    }
    Box(
        Modifier.fillMaxSize().padding(16.dp).pointerInput(Unit) {
            detectTapGestures { if (engine.isPlaying) engine.pause() else engine.play() }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().wrapContentSize().aspectRatio(info.aspect)) {
            VideoSurface(engine, Modifier.fillMaxSize())
            if (crop != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val sx = size.width / info.width
                    val sy = size.height / info.height
                    val window = Rect(crop.left * sx, crop.top * sy, (crop.left + crop.width) * sx, (crop.top + crop.height) * sy)
                    drawPath(
                        Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRect(window) },
                        Color.Black.copy(alpha = 0.6f),
                    )
                    drawRect(Color.White, window.topLeft, window.size, style = Stroke(1.5.dp.toPx()))
                }
            }
            if (!engine.isPlaying) {
                Box(
                    Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIcons.Play, tint = Color.White, size = 32.dp) }
            }
        }
    }
}

private enum class Grab { Start, End, Window }

/**
 * Filmstrip trimmer. The two white handles set the start and end; dragging between them slides
 * the whole selection. The selection never exceeds [maxMs] or drops below a second.
 */
@Composable
private fun Trimmer(
    path: String,
    durationMs: Long,
    maxMs: Long,
    start: Long,
    end: Long,
    onChange: (Long, Long) -> Unit,
    modifier: Modifier,
) {
    val frames by produceState<List<ByteArray?>>(List(FILMSTRIP_FRAMES) { null }, path) {
        val step = durationMs / FILMSTRIP_FRAMES
        val out = MutableList<ByteArray?>(FILMSTRIP_FRAMES) { null }
        for (i in 0 until FILMSTRIP_FRAMES) {
            out[i] = videoFrameJpeg(path, step * i + step / 2, 200)
            value = out.toList()
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val handleW = with(LocalDensity.current) { 16.dp.toPx() }
    // The gesture below is set up once; it reads the current selection through these.
    val curStart by rememberUpdatedState(start)
    val curEnd by rememberUpdatedState(end)
    val change by rememberUpdatedState(onChange)

    BoxWithConstraints(modifier.height(60.dp)) {
        val widthPx = constraints.maxWidth.toFloat()
        // The strip spans the width minus a handle on each side, so both handles stay reachable.
        val trackL = handleW
        val trackW = (widthPx - 2 * handleW).coerceAtLeast(1f)
        fun xOf(ms: Long) = trackL + trackW * ms / durationMs
        fun msOf(x: Float) = (((x - trackL) / trackW) * durationMs).toLong().coerceIn(0, durationMs)

        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.1f))) {
            frames.forEach { f ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (f != null) AsyncImage(model = f, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(durationMs, maxMs) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val sx = xOf(curStart)
                    val ex = xOf(curEnd)
                    val grab = when {
                        abs(down.position.x - (sx - handleW / 2)) < handleW * 1.6f -> Grab.Start
                        abs(down.position.x - (ex + handleW / 2)) < handleW * 1.6f -> Grab.End
                        down.position.x in sx..ex -> Grab.Window
                        else -> return@awaitEachGesture
                    }
                    val start0 = curStart
                    val end0 = curEnd
                    var s: Long
                    var e: Long
                    var acc = 0f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        acc += ch.positionChange().x
                        ch.consume()
                        val dMs = (acc / trackW * durationMs).toLong()
                        when (grab) {
                            Grab.Start -> {
                                val ns = (start0 + dMs).coerceIn(maxOf(0L, end0 - maxMs), end0 - MIN_CLIP_MS)
                                s = ns; e = end0
                            }
                            Grab.End -> {
                                val ne = (end0 + dMs).coerceIn(start0 + MIN_CLIP_MS, minOf(durationMs, start0 + maxMs))
                                s = start0; e = ne
                            }
                            Grab.Window -> {
                                val len = end0 - start0
                                val ns = (start0 + dMs).coerceIn(0L, durationMs - len)
                                s = ns; e = ns + len
                            }
                        }
                        change(s, e)
                    }
                }
            },
        ) {
            val sx = xOf(start)
            val ex = xOf(end)
            val dim = Color.Black.copy(alpha = 0.6f)
            drawRect(dim, Offset(trackL, 0f), Size((sx - trackL).coerceAtLeast(0f), size.height))
            drawRect(dim, Offset(ex, 0f), Size((trackL + trackW - ex).coerceAtLeast(0f), size.height))
            val border = 3.dp.toPx()
            drawRect(accent, Offset(sx, 0f), Size(ex - sx, border))
            drawRect(accent, Offset(sx, size.height - border), Size(ex - sx, border))
            val r = CornerRadius(4.dp.toPx())
            drawRoundRect(accent, Offset(sx - handleW, 0f), Size(handleW, size.height), r)
            drawRoundRect(accent, Offset(ex, 0f), Size(handleW, size.height), r)
            val grip = Color.White
            val gh = size.height * 0.36f
            drawLine(grip, Offset(sx - handleW / 2, size.height / 2 - gh / 2), Offset(sx - handleW / 2, size.height / 2 + gh / 2), 2.dp.toPx())
            drawLine(grip, Offset(ex + handleW / 2, size.height / 2 - gh / 2), Offset(ex + handleW / 2, size.height / 2 + gh / 2), 2.dp.toPx())
        }
    }
}
