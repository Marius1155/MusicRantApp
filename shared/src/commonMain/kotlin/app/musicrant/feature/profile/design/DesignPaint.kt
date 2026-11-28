package app.musicrant.feature.profile.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.musicrant.data.profile.BorderSpec
import app.musicrant.data.profile.Fill
import app.musicrant.ui.theme.LocalIsTopScreen
import app.musicrant.ui.theme.hexToColorOrNull
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** "#RRGGBB" → Color, with a fallback for anything unreadable. */
fun hex(value: String?, fallback: Color = Color.Unspecified): Color = hexToColorOrNull(value) ?: fallback

/**
 * The one colour a solid or gradient fill reads as (its colours averaged) once laid over
 * [under]; null for none, photos and patterns, whose colour isn't known here.
 */
fun Fill.tone(under: Color): Color? {
    if (type !in setOf("solid", "linear", "radial", "sweep")) return null
    val cs = (if (type == "solid") colors.take(1) else colors).mapNotNull(::hexToColorOrNull).ifEmpty { return null }
    val mean = Color(
        red = cs.sumOf { it.red.toDouble() }.toFloat() / cs.size,
        green = cs.sumOf { it.green.toDouble() }.toFloat() / cs.size,
        blue = cs.sumOf { it.blue.toDouble() }.toFloat() / cs.size,
    )
    return mean.copy(alpha = opacity.coerceIn(0f, 1f)).compositeOver(under)
}

val RAINBOW = listOf(
    Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759),
    Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF3B30),
)

/** The brush for a color/gradient fill over [size]; null for none/image/pattern. [spin] turns it, degrees. */
fun fillBrush(fill: Fill, size: Size, spin: Float = 0f): Brush? {
    val colors = fill.colors.map { hex(it, Color.Gray) }.ifEmpty { listOf(Color.Gray) }
    val stops = if (colors.size == 1) colors + colors else colors
    val center = Offset(size.width / 2, size.height / 2)
    return when (fill.type) {
        "solid" -> SolidColor(colors.first())
        "linear" -> {
            val a = (fill.angle + spin) * PI / 180
            val half = max(size.width, size.height) / 2
            val d = Offset((cos(a) * half).toFloat(), (sin(a) * half).toFloat())
            Brush.linearGradient(stops, start = center - d, end = center + d)
        }
        "radial" -> Brush.radialGradient(stops, center = center, radius = max(size.width, size.height) * 0.6f)
        "sweep" -> Brush.sweepGradient(stops, center = center)
        else -> null
    }
}

/**
 * Paints [fill] clipped to [shape], filling this box: a color or gradient, an uploaded photo
 * (cropped, optionally blurred), or a photo repeated as a pattern; then the dim wash. [spin] is
 * read while drawing, so a turning gradient redraws without recomposing.
 */
@Composable
fun FillLayer(fill: Fill, shape: Shape, modifier: Modifier = Modifier, spin: () -> Float = NoSpin) {
    if (fill.type == "none") return
    Box(modifier.clip(shape).graphicsLayer { alpha = fill.opacity.coerceIn(0f, 1f) }) {
        when (fill.type) {
            "image" -> if (!fill.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = fill.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().then(if (fill.blur > 0f) Modifier.blur(fill.blur.dp) else Modifier),
                )
            }
            "pattern" -> if (!fill.imageUrl.isNullOrBlank()) {
                val painter = rememberAsyncImagePainter(fill.imageUrl)
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val t = fill.tile.coerceIn(12f, 400f).dp.toPx()
                        var y = 0f
                        while (y < size.height) {
                            var x = 0f
                            while (x < size.width) {
                                translate(x, y) { with(painter) { draw(Size(t, t)) } }
                                x += t
                            }
                            y += t
                        }
                    },
                )
            }
            else -> Box(
                Modifier.fillMaxSize().drawBehind {
                    fillBrush(fill, size, spin())?.let { drawRect(it) }
                },
            )
        }
        if (fill.dim > 0f) Box(Modifier.fillMaxSize().background(hex(fill.tint, Color.Black).copy(alpha = fill.dim.coerceIn(0f, 1f))))
    }
}

/**
 * Draws [border] along [shape]'s outline, over the content. Solid/gradient/pattern-colored,
 * dashed, dotted, double, a rainbow, or a soft glow; [spin] turns gradient borders.
 */
fun Modifier.designBorder(border: BorderSpec, shape: Shape, spin: () -> Float = NoSpin): Modifier {
    if (border.style == "none" || border.width <= 0f) return this
    return drawWithContent {
        drawContent()
        drawBorder(border, shape, spin())
    }
}

val NoSpin: () -> Float = { 0f }

/**
 * A soft drop shadow following [shape]'s outline, drawn as a few widening translucent strokes.
 * Modifier.shadow on a concave outline (flower, star, heart, wave...) falls back to a full blur
 * on iOS, which redone every frame of an animated picture stalls the whole app.
 */
fun Modifier.softShadow(shape: Shape, color: Color, radius: Float): Modifier {
    if (radius <= 0f) return this
    return drawBehind {
        val r = radius.dp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(0f, r * 0.25f) {
            drawOutline(outline, color.copy(alpha = 0.18f))
            val layers = 5
            for (i in 1..layers) {
                drawOutline(outline, color.copy(alpha = 0.16f * (layers - i + 1) / layers), style = Stroke(r * 2f * i / layers))
            }
        }
    }
}

fun DrawScope.drawBorder(border: BorderSpec, shape: Shape, spin: Float) {
    val w = border.width.dp.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val brush: Brush = when (border.style) {
        "rainbow" -> Brush.sweepGradient(RAINBOW, Offset(size.width / 2, size.height / 2))
        else -> fillBrush(if (border.fill.type in listOf("none", "image", "pattern")) border.fill.copy(type = "solid") else border.fill, size, spin)
            ?: SolidColor(Color.White)
    }
    val alpha = border.fill.opacity.coerceIn(0f, 1f)
    fun stroke(width: Float, effect: PathEffect? = null) = Stroke(width = width, pathEffect = effect)
    // The rainbow and sweep gradients turn by rotating the canvas under them.
    val turn = if (border.spin && (border.style == "rainbow" || border.fill.type == "sweep")) spin else 0f
    rotate(turn) {
        when (border.style) {
            "dashed" -> drawOutline(outline, brush, alpha, stroke(w, PathEffect.dashPathEffect(floatArrayOf(w * 3f, w * 2f))))
            "dotted" -> drawOutline(outline, brush, alpha, Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, w * 2f))))
            "double" -> {
                drawOutline(outline, brush, alpha, stroke(w / 3f))
                // The inner line, inset by the border's width.
                val inset = w * 0.66f
                val inner = shape.createOutline(Size(size.width - inset * 2, size.height - inset * 2), layoutDirection, this)
                translate(inset, inset) { drawOutline(inner, brush, alpha, stroke(w / 3f)) }
            }
            "glow" -> {
                val g = border.glow.dp.toPx()
                val layers = 8
                for (i in layers downTo 1) {
                    drawOutline(outline, brush, alpha * 0.10f * (layers - i + 1) / layers, stroke(w + g * i / layers))
                }
                drawOutline(outline, brush, alpha, stroke(w))
            }
            else -> drawOutline(outline, brush, alpha, stroke(w))
        }
    }
}

/** A continuously turning angle in degrees (0 when [enabled] is false). */
@Composable
fun rememberSpin(enabled: Boolean, periodMs: Int = 4000): State<Float> {
    // A screen covered by another one stays composed; its animations would keep the whole
    // app drawing frames for something nobody can see.
    if (!enabled || !LocalIsTopScreen.current) return remember { mutableFloatStateOf(0f) }
    val t = rememberInfiniteTransition(label = "spin")
    return t.animateFloat(0f, 360f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "angle")
}

/** [from]→[to] on a loop, held at [from] while the screen is covered. */
@Composable
fun rememberLoop(from: Float, to: Float, periodMs: Int): State<Float> {
    if (!LocalIsTopScreen.current) return remember { mutableFloatStateOf(from) }
    val t = rememberInfiniteTransition(label = "loop")
    return t.animateFloat(from, to, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "value")
}

/** 0→1→0 on a loop, for pulsing/floating/twinkling. */
@Composable
fun rememberWave(enabled: Boolean, periodMs: Int = 2400): State<Float> {
    if (!enabled || !LocalIsTopScreen.current) return remember { mutableFloatStateOf(0f) }
    val t = rememberInfiniteTransition(label = "wave")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Reverse), label = "wave")
}

/** Paints whatever this draws (text, an icon) with [brush] instead of its own color. */
fun Modifier.brushTint(brush: Brush?): Modifier =
    if (brush == null) this
    else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(brush, blendMode = BlendMode.SrcIn)
        }
