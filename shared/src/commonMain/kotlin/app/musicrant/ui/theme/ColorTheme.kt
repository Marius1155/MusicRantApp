package app.musicrant.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Client-side mirror of the backend's `app/utils/colors.py` companion logic. A DEAFENING user
 * picks 4 background colors; for each we suggest a readable text color (black/white by WCAG
 * contrast) and a star color (a non-clashing gold, else black/white). Keeping this identical to
 * the server means the live preview matches exactly what `PUT /users/me/colors` stores.
 */

fun Color.toHex(): String {
    fun c(v: Float) = (v * 255f).roundToInt().coerceIn(0, 255)
    return "#" + listOf(c(red), c(green), c(blue)).joinToString("") {
        it.toString(16).padStart(2, '0')
    }
}

/** Parses "#RRGGBB"/"RRGGBB" to a Color, or null if it isn't a valid 6-digit hex. */
fun hexToColorOrNull(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val clean = hex.removePrefix("#").trim()
    if (clean.length != 6) return null
    val value = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}

private fun relativeLuminance(c: Color): Float {
    fun lin(x: Float) = if (x <= 0.03928f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
}

private fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** Black or white, whichever reads better on [bg] (matches backend `_text_on`). */
fun textOn(bg: Color): Color =
    if (contrastRatio(bg, Color.White) >= contrastRatio(bg, Color.Black)) Color.White else Color.Black

// Gold shades tried in order, then min contrast, mirroring the backend star logic.
private val STAR_YELLOWS = listOf(
    "#ffcc00", "#ffd633", "#ffe066", "#e6b800", "#cc9a00", "#fff099", "#b8860b",
).mapNotNull(::hexToColorOrNull)
private const val MIN_STAR_CONTRAST = 3.0f
private val STAR_YELLOW_HUE = rgbToHsl(hexToColorOrNull("#ffcc00")!!).first
private const val STAR_HUE_CLEARANCE = 40f / 360f
private const val STAR_BG_SAT_FLOOR = 0.15f

private fun hueDistance(h1: Float, h2: Float): Float {
    val diff = abs(h1 - h2)
    return min(diff, 1f - diff)
}

/** A readable gold for stars on [bg], or black/white when the bg is itself yellow or no gold fits. */
fun starOn(bg: Color): Color {
    val (bh, bs, _) = rgbToHsl(bg)
    val bgIsYellowish = bs > STAR_BG_SAT_FLOOR && hueDistance(bh, STAR_YELLOW_HUE) < STAR_HUE_CLEARANCE
    if (!bgIsYellowish) {
        STAR_YELLOWS.firstOrNull { contrastRatio(bg, it) >= MIN_STAR_CONTRAST }?.let { return it }
    }
    return textOn(bg)
}

/**
 * The first of [preferred] that still reads as a star on [bg] (3:1, the backend's star floor),
 * else a gold picked for [bg] itself. For stars on a tinted wash: the entity's star colors were
 * chosen against its solid fill, and a wash is much closer to the page than to that fill.
 */
fun readableStarOn(bg: Color, preferred: List<Color>): Color =
    preferred.firstOrNull { contrastRatio(bg, it) >= MIN_STAR_CONTRAST } ?: starOn(bg)

/** The suggested (text, star) companions for an arbitrary background. */
fun companionsFor(bg: Color): Pair<Color, Color> = textOn(bg) to starOn(bg)

// HSL (hue/sat/lightness, all 0..1) — used by the companion logic, matching Python colorsys.
fun rgbToHsl(c: Color): Triple<Float, Float, Float> {
    val r = c.red; val g = c.green; val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    if (mx == mn) return Triple(0f, 0f, l)
    val d = mx - mn
    val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
    val h = when (mx) {
        r -> (g - b) / d + (if (g < b) 6f else 0f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } / 6f
    return Triple(h, s, l)
}

// HSV (hue 0..360, sat/value 0..1) — what the color picker UI works in.
fun Color.toHsv(): Triple<Float, Float, Float> {
    val mx = max(red, max(green, blue))
    val mn = min(red, min(green, blue))
    val d = mx - mn
    val h = when {
        d == 0f -> 0f
        mx == red -> 60f * (((green - blue) / d) % 6f)
        mx == green -> 60f * (((blue - red) / d) + 2f)
        else -> 60f * (((red - green) / d) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (mx == 0f) 0f else d / mx
    return Triple(h, s, mx)
}

fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val hh = ((h % 360f) + 360f) % 360f
    val c = v * s
    val x = c * (1f - abs((hh / 60f) % 2f - 1f))
    val m = v - c
    val (r, g, b) = when {
        hh < 60f -> Triple(c, x, 0f)
        hh < 120f -> Triple(x, c, 0f)
        hh < 180f -> Triple(0f, c, x)
        hh < 240f -> Triple(0f, x, c)
        hh < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m)
}
