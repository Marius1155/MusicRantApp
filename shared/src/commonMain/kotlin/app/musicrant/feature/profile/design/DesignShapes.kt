package app.musicrant.feature.profile.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import app.musicrant.data.profile.ShapeSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Every shape a picture, banner, card or sticker can take, by [ShapeSpec.kind]. */
val SHAPE_KINDS = listOf(
    "circle", "rounded", "square", "squircle", "hexagon", "octagon", "diamond",
    "star", "heart", "flower", "blob", "arch", "ticket", "wave",
)

/** Sticker-only glyph shapes (on top of the ones above). */
val STICKER_GLYPHS = listOf("sparkle", "bolt", "crown", "moon", "flame", "burst")

fun shapeOf(spec: ShapeSpec): Shape = when (spec.kind) {
    "circle" -> CircleShape
    "rounded" -> RoundedCornerShape(percent = (spec.corner.coerceIn(0f, 0.5f) * 100).toInt())
    "square" -> RectangleShape
    else -> GenericShape { size, _ -> addPath(pathFor(spec.kind, size, spec.points)) }
}

/** The outline of [kind] filling [size]. */
fun pathFor(kind: String, size: Size, points: Int = 5): Path {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val cy = h / 2
    val r = min(w, h) / 2
    return when (kind) {
        "squircle" -> superellipse(size, 4.5f)
        "hexagon" -> polygon(cx, cy, w / 2, h / 2, 6, -PI / 2)
        "octagon" -> polygon(cx, cy, w / 2, h / 2, 8, -PI / 8)
        "diamond" -> polygon(cx, cy, w / 2, h / 2, 4, -PI / 2)
        "star" -> star(cx, cy, w / 2, h / 2, points.coerceIn(4, 16), 0.52f)
        "sparkle" -> star(cx, cy, w / 2, h / 2, 4, 0.28f)
        "burst" -> star(cx, cy, w / 2, h / 2, 14, 0.78f)
        "heart" -> heart(size)
        "flower" -> polar(cx, cy, r) { t -> 0.78f + 0.22f * cos(points.coerceIn(3, 12) * t).toFloat() }
        "blob" -> polar(cx, cy, r) { t -> 0.9f + 0.07f * sin(3 * t).toFloat() + 0.04f * cos(5 * t + 1).toFloat() }
        "arch" -> Path().apply {
            val rr = w / 2
            moveTo(0f, h)
            lineTo(0f, rr)
            arcTo(Rect(0f, 0f, w, 2 * rr), 180f, 180f, false)
            lineTo(w, h)
            close()
        }
        "ticket" -> Path().apply {
            // A rectangle with a round bite out of each side.
            val bite = min(w, h) * 0.12f
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, cy - bite)
            arcTo(Rect(w - bite, cy - bite, w + bite, cy + bite), 270f, -180f, false)
            lineTo(w, h); lineTo(0f, h); lineTo(0f, cy + bite)
            arcTo(Rect(-bite, cy - bite, bite, cy + bite), 90f, -180f, false)
            close()
        }
        "wave" -> Path().apply {
            // Flat on top, a soft wave along the bottom.
            val amp = h * 0.07f
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - amp)
            val steps = 48
            for (i in steps downTo 0) {
                val x = w * i / steps
                val y = h - amp + amp * sin(2 * PI * 1.5 * i / steps).toFloat()
                lineTo(x, y)
            }
            close()
        }
        "bolt" -> Path().apply {
            moveTo(w * 0.58f, 0f); lineTo(w * 0.12f, h * 0.58f); lineTo(w * 0.46f, h * 0.58f)
            lineTo(w * 0.36f, h); lineTo(w * 0.88f, h * 0.4f); lineTo(w * 0.54f, h * 0.4f); close()
        }
        "crown" -> Path().apply {
            moveTo(w * 0.05f, h * 0.85f); lineTo(w * 0.05f, h * 0.25f); lineTo(w * 0.3f, h * 0.55f)
            lineTo(w * 0.5f, h * 0.12f); lineTo(w * 0.7f, h * 0.55f); lineTo(w * 0.95f, h * 0.25f)
            lineTo(w * 0.95f, h * 0.85f); close()
        }
        "moon" -> {
            val disc = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
            val cut = Path().apply { addOval(Rect(cx - r * 0.45f, cy - r * 1.05f, cx + r * 1.4f, cy + r * 0.85f)) }
            Path().apply { op(disc, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
        }
        "flame" -> Path().apply {
            moveTo(cx, 0f)
            cubicTo(w * 0.95f, h * 0.35f, w * 0.95f, h * 0.9f, cx, h)
            cubicTo(w * 0.05f, h * 0.9f, w * 0.1f, h * 0.5f, w * 0.35f, h * 0.35f)
            cubicTo(w * 0.35f, h * 0.55f, w * 0.45f, h * 0.6f, w * 0.5f, h * 0.55f)
            cubicTo(w * 0.4f, h * 0.35f, w * 0.5f, h * 0.15f, cx, 0f)
            close()
        }
        else -> Path().apply { addOval(Rect(0f, 0f, w, h)) }
    }
}

private fun polygon(cx: Float, cy: Float, rx: Float, ry: Float, n: Int, start: Double) = Path().apply {
    for (i in 0 until n) {
        val a = start + 2 * PI * i / n
        val x = cx + rx * cos(a).toFloat()
        val y = cy + ry * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun star(cx: Float, cy: Float, rx: Float, ry: Float, n: Int, inner: Float) = Path().apply {
    for (i in 0 until n * 2) {
        val a = -PI / 2 + PI * i / n
        val k = if (i % 2 == 0) 1f else inner
        val x = cx + rx * k * cos(a).toFloat()
        val y = cy + ry * k * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun polar(cx: Float, cy: Float, r: Float, radius: (Double) -> Float) = Path().apply {
    val steps = 120
    for (i in 0..steps) {
        val t = 2 * PI * i / steps
        val rr = r * radius(t)
        val x = cx + rr * cos(t).toFloat()
        val y = cy + rr * sin(t).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun superellipse(size: Size, n: Float) = Path().apply {
    val a = size.width / 2
    val b = size.height / 2
    val steps = 120
    for (i in 0..steps) {
        val t = 2 * PI * i / steps
        val c = cos(t)
        val s = sin(t)
        val x = a + a * sign(c).toFloat() * abs(c).pow(2.0 / n).toFloat()
        val y = b + b * sign(s).toFloat() * abs(s).pow(2.0 / n).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun heart(size: Size) = Path().apply {
    val w = size.width
    val h = size.height
    moveTo(w / 2, h * 0.92f)
    cubicTo(w * 0.1f, h * 0.62f, -w * 0.05f, h * 0.28f, w * 0.26f, h * 0.1f)
    cubicTo(w * 0.4f, h * 0.02f, w * 0.5f, h * 0.18f, w / 2, h * 0.24f)
    cubicTo(w * 0.5f, h * 0.18f, w * 0.6f, h * 0.02f, w * 0.74f, h * 0.1f)
    cubicTo(w * 1.05f, h * 0.28f, w * 0.9f, h * 0.62f, w / 2, h * 0.92f)
    close()
}
