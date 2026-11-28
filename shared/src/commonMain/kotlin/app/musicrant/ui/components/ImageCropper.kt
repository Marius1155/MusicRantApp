package app.musicrant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.CropSource
import app.musicrant.core.platform.FullscreenDialog
import app.musicrant.core.platform.loadCropSource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What an image is being cropped for: its shape ([aspect] = width / height), the widest it's
 * worth exporting, and whether it's shown in a circle (avatars) so the guide matches.
 */
data class CropSpec(
    val title: String,
    val aspect: Float,
    val maxWidth: Int,
    val circle: Boolean = false,
    /**
     * Shapes the user can switch between; empty = fixed to [aspect]. A null ratio = the
     * picture's own; [FREE] = freeform, where the frame's edges and corners are dragged to any shape.
     */
    val choices: List<Pair<String, Float?>> = emptyList(),
) {
    companion object {
        /** Marks the freeform choice in [choices]. */
        const val FREE = -1f

        val Avatar = CropSpec("Profile photo", 1f, 1024, circle = true)
        val Banner = CropSpec("Banner", 3f, 2048)
        val GroupPhoto = CropSpec("Group photo", 1f, 1024, circle = true)
        val Cover = CropSpec("Cover", 1f, 1200)
        /** Photos for posts and messages: any shape, starting from the photo's own. */
        val Photo = CropSpec(
            "Edit photo", 0f, 2048,
            choices = listOf("Original" to null, "Free" to FREE, "Square" to 1f, "4:5" to 0.8f, "16:9" to 16f / 9f),
        )
        /** Framing a video (the editor's crop tab): the same shapes plus tall 9:16. */
        val Video = CropSpec(
            "Crop", 0f, 1920,
            choices = listOf("Original" to null, "Free" to FREE, "Square" to 1f, "4:5" to 0.8f, "9:16" to 9f / 16f, "16:9" to 16f / 9f),
        )
    }
}

/**
 * Full-screen crop: the whole photo stays still and the frame (in the shape of [spec], or any
 * shape on "Free") is moved, pinched and resized over it by its edges and corners. The frame
 * never leaves the photo, so the result has no empty borders; Done exports exactly the pixels
 * inside it.
 */
@Composable
fun ImageCropperDialog(bytes: ByteArray, spec: CropSpec, onCancel: () -> Unit, onCropped: (ByteArray) -> Unit) {
    val source by produceState<CropSource?>(null, bytes) { value = loadCropSource(bytes) }
    var failed by remember(bytes) { mutableStateOf(false) }
    LaunchedEffect(bytes) {
        // A source that never arrives means the bytes weren't an image.
        kotlinx.coroutines.delay(10_000)
        if (source == null) failed = true
    }
    FullscreenDialog(onDismissRequest = onCancel) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val s = source
            when {
                s != null -> PhotoCropper(s, spec, onCancel, onCropped)
                failed -> Text("Couldn't open that image.", color = Color.White, modifier = Modifier.align(Alignment.Center))
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
        }
    }
}

@Composable
private fun PhotoCropper(source: CropSource, spec: CropSpec, onCancel: () -> Unit, onCropped: (ByteArray) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = rememberCropState(source.width, source.height, spec)
    var exporting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        CropTopBar(
            title = spec.title,
            onCancel = onCancel,
            busy = exporting,
            doneEnabled = state.geo.ready,
            onDone = {
                exporting = true
                scope.launch {
                    val r = state.geo.cropRect()
                    val bytes = withContext(Dispatchers.Default) {
                        val left = r.left.roundToInt().coerceIn(0, source.width - 1)
                        val top = r.top.roundToInt().coerceIn(0, source.height - 1)
                        val w = r.width.roundToInt().coerceIn(1, source.width - left)
                        val h = r.height.roundToInt().coerceIn(1, source.height - top)
                        // Never upscale past the pixels actually inside the frame.
                        val outW = min(spec.maxWidth, w).coerceAtLeast(1)
                        val outH = (outW * h.toFloat() / w).roundToInt().coerceAtLeast(1)
                        source.export(left, top, w, h, outW, outH)
                    }
                    exporting = false
                    onCropped(bytes)
                }
            },
        )
        CropArea(source.bitmap, state, spec.circle, Modifier.fillMaxWidth().weight(1f))
        CropChoices(spec, state)
        CropHint(state.freeform)
    }
}

@Composable
internal fun CropTopBar(title: String, onCancel: () -> Unit, busy: Boolean, doneEnabled: Boolean, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onCancel) { Text("Cancel", color = Color.White) }
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onDone, enabled = !busy && doneEnabled) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else Text("Done", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun CropHint(freeform: Boolean) {
    Text(
        if (freeform) "Drag the frame to move it · drag its edges or corners to reshape it"
        else "Drag the frame to move it · drag a corner or pinch to resize it",
        color = Color.White.copy(alpha = 0.7f),
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
    )
}

/** The shape pills (Original / Free / Square / …) when [spec] offers a choice. */
@Composable
internal fun CropChoices(spec: CropSpec, state: CropState) {
    if (spec.choices.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp, start = 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        spec.choices.forEach { c ->
            val on = c == state.choice
            Text(
                c.first,
                color = if (on) Color.Black else Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.15f))
                    .clickable { state.choose(c) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Which shape is chosen and the geometry it drives; survives the crop area being re-measured. */
internal class CropState(val srcW: Int, val srcH: Int, val spec: CropSpec) {
    val geo = CropGeometry(srcW, srcH)
    var choice by mutableStateOf(spec.choices.firstOrNull())
        private set
    val freeform: Boolean get() = choice?.second == CropSpec.FREE

    /** The fixed shape for the current choice; null = freeform. */
    val aspect: Float?
        get() = when {
            spec.choices.isEmpty() -> spec.aspect
            freeform -> null
            else -> choice?.second ?: (srcW.toFloat() / srcH)
        }

    fun choose(c: Pair<String, Float?>) {
        if (c == choice) return
        choice = c
        geo.freeform = freeform
        // The largest frame of the new shape (the whole picture on Free), centred.
        geo.reset(aspect ?: (srcW.toFloat() / srcH))
    }

    init { geo.freeform = freeform }
}

@Composable
internal fun rememberCropState(srcW: Int, srcH: Int, spec: CropSpec): CropState =
    remember(srcW, srcH, spec) { CropState(srcW, srcH, spec) }

private enum class Handle(val l: Boolean, val t: Boolean, val r: Boolean, val b: Boolean) {
    TopLeft(true, true, false, false), Top(false, true, false, false), TopRight(false, true, true, false),
    Left(true, false, false, false), Right(false, false, true, false),
    BottomLeft(true, false, false, true), Bottom(false, false, false, true), BottomRight(false, false, true, true);

    val corner: Boolean get() = (l || r) && (t || b)
}

/**
 * The picture, fitted whole inside the viewport and never moving ([image], screen pixels), and
 * the frame over it. [cropRect] reads the frame back in source pixels, so export uses exactly
 * what is on screen.
 */
internal class CropGeometry(private val srcW: Int, private val srcH: Int) {
    var viewport by mutableStateOf(Rect.Zero)
        private set
    var image by mutableStateOf(Rect.Zero)
        private set
    var frame by mutableStateOf(Rect.Zero)
    var freeform = false
    private var initialized = false

    val ready: Boolean get() = !frame.isEmpty

    /** Screen pixels per source pixel. */
    private val scale get() = image.width / srcW

    /** Re-measured (first layout, rotation): keep the same crop in the new space. */
    fun onViewport(vp: Rect, aspect: Float) {
        val keep = if (initialized && ready) cropRect() else null
        viewport = vp
        image = fit(srcW.toFloat() / srcH, vp)
        if (keep != null) show(keep) else reset(aspect)
        initialized = true
    }

    /** The largest frame of [aspect] on the picture, centred. */
    fun reset(aspect: Float) {
        if (image.isEmpty) return
        frame = fit(aspect, image)
    }

    /** Frame exactly [crop] (source pixels). */
    fun show(crop: Rect) {
        if (image.isEmpty || crop.isEmpty) return
        val s = scale
        frame = Rect(image.left + crop.left * s, image.top + crop.top * s, image.left + crop.right * s, image.top + crop.bottom * s)
    }

    fun cropRect(): Rect {
        val s = scale
        return Rect((frame.left - image.left) / s, (frame.top - image.top) / s, (frame.right - image.left) / s, (frame.bottom - image.top) / s)
    }

    /** Slide the frame by [d], stopping at the picture's edges. */
    fun move(d: Offset) {
        frame = keepInside(frame.translate(d))
    }

    /** Pinch: grow or shrink the frame about its centre (same shape), moving it by [pan]. */
    fun pinch(zoom: Float, pan: Offset, minSize: Float) {
        val f = frame
        val a = f.width / f.height
        val maxW = min(image.width, image.height * a)
        val w = (f.width * zoom).coerceIn(min(minWidth(a, minSize), maxW), maxW)
        val h = w / a
        val c = f.center + pan
        frame = keepInside(Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2))
    }

    /** Which edge/corner of the frame [p] grabs, within [reach] pixels; null = the frame itself (or nothing). */
    fun hit(p: Offset, reach: Float): Any? {
        if (frame.isEmpty) return null
        val nearL = abs(p.x - frame.left) < reach
        val nearR = abs(p.x - frame.right) < reach
        val nearT = abs(p.y - frame.top) < reach
        val nearB = abs(p.y - frame.bottom) < reach
        val inX = p.x > frame.left - reach && p.x < frame.right + reach
        val inY = p.y > frame.top - reach && p.y < frame.bottom + reach
        return when {
            nearL && nearT -> Handle.TopLeft
            nearR && nearT -> Handle.TopRight
            nearL && nearB -> Handle.BottomLeft
            nearR && nearB -> Handle.BottomRight
            nearT && inX -> Handle.Top
            nearB && inX -> Handle.Bottom
            nearL && inY -> Handle.Left
            nearR && inY -> Handle.Right
            else -> null
        }
    }

    /**
     * Drag [handle] by [d] (the total since the gesture began on [start]). Freeform moves just the
     * grabbed edges; a fixed [aspect] keeps its shape, growing away from the opposite corner (or
     * edge). Always on the picture and at least [minSize] across.
     */
    fun resize(handle: Any, start: Rect, d: Offset, minSize: Float, aspect: Float?) {
        val h = handle as Handle
        if (aspect == null) {
            val m = min(minSize, min(image.width, image.height))
            var l = start.left
            var t = start.top
            var r = start.right
            var b = start.bottom
            if (h.l) l = (l + d.x).coerceIn(image.left, r - m)
            if (h.r) r = (r + d.x).coerceIn(l + m, image.right)
            if (h.t) t = (t + d.y).coerceIn(image.top, b - m)
            if (h.b) b = (b + d.y).coerceIn(t + m, image.bottom)
            frame = Rect(l, t, r, b)
            return
        }
        val a = aspect
        val minW = minWidth(a, minSize)
        when {
            h.corner -> {
                // The opposite corner stays put.
                val ax = if (h.l) start.right else start.left
                val ay = if (h.t) start.bottom else start.top
                val px = (if (h.l) start.left else start.right) + d.x
                val py = (if (h.t) start.top else start.bottom) + d.y
                val wx = if (h.l) ax - px else px - ax
                val hy = if (h.t) ay - py else py - ay
                val maxW = min(
                    if (h.l) ax - image.left else image.right - ax,
                    (if (h.t) ay - image.top else image.bottom - ay) * a,
                )
                val w = max(wx, hy * a).coerceIn(min(minW, maxW), maxW)
                val fh = w / a
                val left = if (h.l) ax - w else ax
                val top = if (h.t) ay - fh else ay
                frame = Rect(left, top, left + w, top + fh)
            }
            h.l || h.r -> {
                // The opposite edge stays put; the frame grows evenly up and down.
                val ax = if (h.l) start.right else start.left
                val cy = start.center.y
                val maxW = min(
                    if (h.l) ax - image.left else image.right - ax,
                    2 * min(cy - image.top, image.bottom - cy) * a,
                )
                val w = (if (h.l) start.width - d.x else start.width + d.x).coerceIn(min(minW, maxW), maxW)
                val fh = w / a
                val left = if (h.l) ax - w else ax
                frame = Rect(left, cy - fh / 2, left + w, cy + fh / 2)
            }
            else -> {
                val ay = if (h.t) start.bottom else start.top
                val cx = start.center.x
                val maxW = min(
                    (if (h.t) ay - image.top else image.bottom - ay) * a,
                    2 * min(cx - image.left, image.right - cx),
                )
                val w = ((if (h.t) start.height - d.y else start.height + d.y) * a).coerceIn(min(minW, maxW), maxW)
                val fh = w / a
                val top = if (h.t) ay - fh else ay
                frame = Rect(cx - w / 2, top, cx + w / 2, top + fh)
            }
        }
    }

    /** The narrowest a frame of [a] may get: its shorter side at least [minSize] (or the picture's). */
    private fun minWidth(a: Float, minSize: Float): Float {
        val m = min(minSize, min(image.width, image.height))
        return if (a >= 1f) m * a else m
    }

    private fun keepInside(r: Rect): Rect {
        val dx = when {
            r.left < image.left -> image.left - r.left
            r.right > image.right -> image.right - r.right
            else -> 0f
        }
        val dy = when {
            r.top < image.top -> image.top - r.top
            r.bottom > image.bottom -> image.bottom - r.bottom
            else -> 0f
        }
        return r.translate(dx, dy)
    }
}

/** The largest rect of [aspect] that fits [inside], centred. */
private fun fit(aspect: Float, inside: Rect): Rect {
    val w = min(inside.width, inside.height * aspect)
    val h = w / aspect
    return Rect(Offset(inside.center.x - w / 2, inside.center.y - h / 2), Size(w, h))
}

/**
 * The crop surface: the whole [image], still, with the frame over it and the outside dimmed,
 * thirds while moving, and handles. Gestures: drag inside the frame to move it; drag an edge or
 * corner to resize it; pinch to grow or shrink it; double-tap for the largest frame again.
 */
@Composable
internal fun CropArea(image: ImageBitmap, state: CropState, circle: Boolean, modifier: Modifier) {
    val geo = state.geo
    val density = LocalDensity.current
    val margin = with(density) { 24.dp.toPx() }
    val reach = with(density) { 28.dp.toPx() }
    val minSize = with(density) { 64.dp.toPx() }
    var interacting by remember { mutableStateOf(false) }

    Canvas(
        modifier
            .onSizeChanged { sz ->
                val vp = Rect(margin, margin, sz.width - margin, sz.height - margin)
                if (vp != geo.viewport && vp.width > 0 && vp.height > 0) {
                    geo.onViewport(vp, state.aspect ?: (state.srcW.toFloat() / state.srcH))
                }
            }
            .pointerInput(geo) {
                detectTapGestures(onDoubleTap = {
                    geo.reset(state.aspect ?: (state.srcW.toFloat() / state.srcH))
                })
            }
            .pointerInput(geo) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // An edge or corner resizes; anywhere else moves the frame.
                    var handle = geo.hit(down.position, reach)
                    val start = geo.frame
                    var total = Offset.Zero
                    interacting = true
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        if (event.changes.count { it.pressed } >= 2) {
                            // A second finger turns it into a pinch for the rest of the gesture.
                            handle = null
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) geo.pinch(zoom, pan, minSize)
                        } else {
                            val h = handle
                            if (h != null) {
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                total += ch.positionChange()
                                geo.resize(h, start, total, minSize, state.aspect)
                            } else {
                                val pan = event.calculatePan()
                                if (pan != Offset.Zero) geo.move(pan)
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                    interacting = false
                }
            },
    ) {
        val f = geo.frame
        if (f.isEmpty) return@Canvas
        val img = geo.image
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(img.left.roundToInt(), img.top.roundToInt()),
            dstSize = IntSize(img.width.roundToInt(), img.height.roundToInt()),
            filterQuality = FilterQuality.High,
        )
        // Dim everything outside the frame (a circle for avatars, the rectangle otherwise).
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            if (circle) addOval(f) else addRect(f)
        }
        drawPath(outside, Color.Black.copy(alpha = 0.6f))
        val stroke = Stroke(width = 1.5.dp.toPx())
        if (circle) drawOval(Color.White, f.topLeft, f.size, style = stroke)
        else drawRect(Color.White, f.topLeft, f.size, style = stroke)
        // Rule-of-thirds guides while moving.
        if (interacting) {
            val guide = Color.White.copy(alpha = 0.45f)
            for (i in 1..2) {
                val x = f.left + f.width * i / 3
                val y = f.top + f.height * i / 3
                drawLine(guide, Offset(x, f.top), Offset(x, f.bottom), 1.dp.toPx())
                drawLine(guide, Offset(f.left, y), Offset(f.right, y), 1.dp.toPx())
            }
        }
        if (circle) {
            // Knobs where the circle meets its edges: what to grab.
            val r = 6.dp.toPx()
            listOf(Offset(f.center.x, f.top), Offset(f.center.x, f.bottom), Offset(f.left, f.center.y), Offset(f.right, f.center.y))
                .forEach { drawCircle(Color.White, r, it) }
        } else {
            // Corner marks: what to grab.
            val len = 22.dp.toPx()
            val w = 4.dp.toPx()
            listOf(
                f.topLeft to Offset(1f, 1f), Offset(f.right, f.top) to Offset(-1f, 1f),
                Offset(f.left, f.bottom) to Offset(1f, -1f), f.bottomRight to Offset(-1f, -1f),
            ).forEach { (c, dir) ->
                drawLine(Color.White, c, c + Offset(len * dir.x, 0f), w, StrokeCap.Round)
                drawLine(Color.White, c, c + Offset(0f, len * dir.y), w, StrokeCap.Round)
            }
            // A short bar mid-edge on a freeform frame: edges reshape it too.
            if (state.freeform) {
                val bar = 18.dp.toPx()
                drawLine(Color.White, Offset(f.center.x - bar / 2, f.top), Offset(f.center.x + bar / 2, f.top), w, StrokeCap.Round)
                drawLine(Color.White, Offset(f.center.x - bar / 2, f.bottom), Offset(f.center.x + bar / 2, f.bottom), w, StrokeCap.Round)
                drawLine(Color.White, Offset(f.left, f.center.y - bar / 2), Offset(f.left, f.center.y + bar / 2), w, StrokeCap.Round)
                drawLine(Color.White, Offset(f.right, f.center.y - bar / 2), Offset(f.right, f.center.y + bar / 2), w, StrokeCap.Round)
            }
        }
    }
}
