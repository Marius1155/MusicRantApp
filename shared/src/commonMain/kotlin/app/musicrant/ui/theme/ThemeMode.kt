package app.musicrant.ui.theme

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** Persists the user's theme choice and exposes it as a flow the root theme observes. */
class ThemeController(private val settings: Settings) {

    private val _mode = MutableStateFlow(
        settings.getStringOrNull(KEY)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun setMode(mode: ThemeMode) {
        _mode.value = mode
        settings.putString(KEY, mode.name)
    }

    private companion object {
        const val KEY = "theme_mode"
    }
}
