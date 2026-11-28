package app.musicrant.ui.theme

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * False for a screen that is still composed but covered by another (the one under the top of
 * the stack, kept alive for swipe-back). Only the top screen may publish the accent: an album
 * underneath kept republishing its cover's colour as its carousel advanced, overriding the
 * profile or page actually on screen.
 */
val LocalIsTopScreen = androidx.compose.runtime.compositionLocalOf { true }

/** The accent pair a detail view publishes: one color per appearance, like the old app kept
 * `accentColorLightMode` / `accentColorDarkMode` side by side so switching appearance was instant. */
data class AccentColors(val light: Color, val dark: Color) {
    fun forScheme(dark: Boolean): Color = if (dark) this.dark else light
}

/**
 * The app's live accent color — the port of the old iOS `DataManager.shared.accentColor(for:)`.
 *
 * Opening a project (and flipping through its covers) publishes the cover's secondary color here,
 * and [AppTheme] folds it into `colorScheme.primary`, so the whole app — buttons, tabs, chat
 * bubbles — recolors to whatever you're currently looking at. A singleton (not a Koin binding)
 * because it's UI-only, process-wide state that outlives any one screen's ViewModel.
 */
object AppAccent {
    private val _colors = MutableStateFlow<AccentColors?>(null)
    val colors: StateFlow<AccentColors?> = _colors.asStateFlow()

    fun set(light: Color, dark: Color) {
        _colors.value = AccentColors(light, dark)
    }

    /** Back to the built-in accent (e.g. on logout). */
    fun reset() {
        _colors.value = null
    }
}
