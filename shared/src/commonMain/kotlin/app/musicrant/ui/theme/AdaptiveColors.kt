package app.musicrant.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.musicrant.data.catalog.Colors12

/** Parses "#RRGGBB" (or "RRGGBB") into a Compose Color; falls back to [fallback] on bad input. */
fun parseHexColor(hex: String?, fallback: Color = Color.Gray): Color {
    if (hex.isNullOrBlank()) return fallback
    val clean = hex.removePrefix("#").trim()
    if (clean.length != 6 && clean.length != 8) return fallback
    val value = clean.toLongOrNull(16) ?: return fallback
    return if (clean.length == 6) {
        Color(0xFF000000 or value)
    } else {
        Color(value)
    }
}

/**
 * The colors picked for the current light/dark mode.
 * - [primary]: fill for big colorful boxes; [onPrimary] / [primaryStar] sit on it.
 * - [secondary]: the accent for text on the normal page background.
 * - [secondaryStar] / [onSecondary]: for content drawn ON a [secondary] fill (rating badges).
 *
 * Both star colors are computed against a colored background. Stars drawn on the plain page
 * background belong to no entity, so they use [StarGold] instead.
 */
data class ResolvedColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryStar: Color,
    val secondary: Color,
    val secondaryStar: Color,
    /** Readable text on a [secondary] fill (rating badges on artwork). */
    val onSecondary: Color = secondary,
)

fun Colors12.resolve(dark: Boolean): ResolvedColors = if (dark) {
    ResolvedColors(
        primary = parseHexColor(primaryDark),
        onPrimary = parseHexColor(primaryDarkText),
        primaryStar = parseHexColor(primaryDarkStar),
        secondary = parseHexColor(secondaryDark),
        secondaryStar = parseHexColor(secondaryDarkStar),
        onSecondary = parseHexColor(secondaryDarkText),
    )
} else {
    ResolvedColors(
        primary = parseHexColor(primaryLight),
        onPrimary = parseHexColor(primaryLightText),
        primaryStar = parseHexColor(primaryLightStar),
        secondary = parseHexColor(secondaryLight),
        secondaryStar = parseHexColor(secondaryLightStar),
        onSecondary = parseHexColor(secondaryLightText),
    )
}

/**
 * The plain rating gold. Stars only take an entity's color when they sit on that entity's colored
 * box; anywhere they sit on the app background (search results, cards, review ratings) they're
 * this, so a rating never inherits the accent of whatever page you last visited.
 */
val StarGold: Color
    @Composable get() = if (LocalIsDark.current) Color(0xFFFFCC00) else Color(0xFFFFC107)
