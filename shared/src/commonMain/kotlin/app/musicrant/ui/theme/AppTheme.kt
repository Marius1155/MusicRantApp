package app.musicrant.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

// Neutral, brand-agnostic base. Entity color comes from the adaptive 12-color set,
// so the Material scheme stays calm and lets album/artist colors do the talking.
private val Accent = Color(0xFF58ACC1)
private val AccentDark = Color(0xFF8CCDDE)  // lighter tint so it reads on the dark background

// Material's default secondary/tertiary/container roles are purple; override them all with the
// accent + neutral grays so no stray purple (chips, selection pills, switches, FABs) leaks in.
private val LightScheme = lightColorScheme(
    primary = Accent,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE7EE),
    onPrimaryContainer = Color(0xFF0A3A45),
    secondary = Color(0xFF55595F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E2E6),
    onSecondaryContainer = Color(0xFF2A2C30),
    tertiary = Color(0xFF55595F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE0E2E6),
    onTertiaryContainer = Color(0xFF2A2C30),
    background = Color(0xFFFDFCFF),
    surface = Color(0xFFFDFCFF),
    surfaceVariant = Color(0xFFE9E7F0),
)

private val DarkScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF06272F),
    primaryContainer = Color(0xFF13424E),
    onPrimaryContainer = Color(0xFFB8E4EF),
    secondary = Color(0xFFBABDC3),
    onSecondary = Color(0xFF262A2F),
    secondaryContainer = Color(0xFF303138),
    onSecondaryContainer = Color(0xFFE2E3E8),
    tertiary = Color(0xFFBABDC3),
    onTertiary = Color(0xFF262A2F),
    tertiaryContainer = Color(0xFF303138),
    onTertiaryContainer = Color(0xFFE2E3E8),
    background = Color(0xFF0F0E13),
    surface = Color(0xFF15141A),
    surfaceVariant = Color(0xFF26242E),
)

/** True when the app is currently rendering dark, so adaptive colors pick the dark variant. */
val LocalIsDark = staticCompositionLocalOf { false }

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val base = if (dark) DarkScheme else LightScheme

    // Whatever the user last looked at lends the app its accent (see AppAccent). Cross-fading
    // instead of snapping is what made the old app feel alive as covers flipped by.
    val accent by AppAccent.colors.collectAsState()
    val target = accent?.forScheme(dark) ?: base.primary
    val animated by animateColorAsState(target, tween(ACCENT_FADE_MS), label = "accent")
    val primary = if (accent == null) base.primary else animated
    // Material derives the surfaceContainer roles (sheets, dialogs, menus) from its purple
    // baseline; washing the live accent over the surface instead keeps them in the app's color.
    fun wash(light: Float, darkAlpha: Float) =
        primary.copy(alpha = if (dark) darkAlpha else light).compositeOver(base.surface)
    val scheme = base.copy(
        primary = primary,
        onPrimary = if (accent == null) base.onPrimary else textOn(animated),
        surfaceContainerLowest = wash(0.02f, 0.04f),
        surfaceContainerLow = wash(0.05f, 0.08f),
        surfaceContainer = wash(0.07f, 0.11f),
        surfaceContainerHigh = wash(0.10f, 0.15f),
        surfaceContainerHighest = wash(0.13f, 0.19f),
        surfaceTint = primary,
    )

    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
    ) {
        // Material3 defaults LocalContentColor to *black* and only ever fixes it inside a
        // Surface. A screen that paints its own background (or sits in a plain Box, like every
        // pushed destination in SwipeBackHost) therefore drew black text - invisible in dark
        // mode. Anchoring it to the scheme gives every screen a readable default; a Surface
        // still overrides it locally wherever one paints a different colour.
        CompositionLocalProvider(
            LocalIsDark provides dark,
            LocalContentColor provides scheme.onBackground,
            content = content,
        )
    }
}

/**
 * The app's light or dark theme, whichever reads on [surface], for content drawn over a colour
 * the theme didn't choose (a member's designed page or post card). Null leaves the theme alone.
 */
@Composable
fun ThemeFor(surface: Color?, content: @Composable () -> Unit) {
    val dark = surface?.let { textOn(it) == Color.White } ?: LocalIsDark.current
    if (dark == LocalIsDark.current) content() else AppTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, content)
}

/** How long every accent-driven color takes to cross-fade (the old app's `.easeInOut`). */
const val ACCENT_FADE_MS = 350
