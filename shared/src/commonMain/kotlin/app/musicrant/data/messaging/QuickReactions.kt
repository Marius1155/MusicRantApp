package app.musicrant.data.messaging

import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.UpdateSettingsRequest
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The bar's defaults; mirrors the API's DEFAULT_QUICK_REACTIONS. */
val DEFAULT_QUICK_REACTIONS = listOf("❤️", "😂", "👍", "😮", "😢", "🔥")
const val QUICK_REACTIONS_MAX = 8

/**
 * The emojis offered when long-pressing a message; the first is also what a double-tap sends.
 *
 * They're stored on the account (user settings), so a new device gets the same bar. A local copy
 * shows them immediately on launch and offline; [refresh] pulls the account's list, and [set]
 * saves optimistically and reverts if the server refuses.
 */
class QuickReactionsStore(
    private val profiles: ProfileRepository,
    private val local: Settings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _emojis = MutableStateFlow(load())
    val emojis: StateFlow<List<String>> = _emojis.asStateFlow()

    fun refresh() {
        scope.launch {
            runCatching { profiles.settings().quickReactions }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let(::apply)
        }
    }

    fun set(emojis: List<String>) {
        val next = emojis.distinct().take(QUICK_REACTIONS_MAX).ifEmpty { DEFAULT_QUICK_REACTIONS }
        val previous = _emojis.value
        apply(next)
        scope.launch {
            runCatching { profiles.updateSettings(UpdateSettingsRequest(quickReactions = next)) }
                .onSuccess { saved -> saved.quickReactions.takeIf { it.isNotEmpty() }?.let(::apply) }
                .onFailure { apply(previous) }
        }
    }

    /** Called on logout, so the next account starts from its own list. */
    fun clear() {
        local.remove(KEY)
        _emojis.value = DEFAULT_QUICK_REACTIONS
    }

    private fun apply(list: List<String>) {
        _emojis.value = list
        local.putString(KEY, list.joinToString(SEP))
    }

    private fun load(): List<String> =
        local.getStringOrNull(KEY)?.split(SEP)?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_QUICK_REACTIONS

    private companion object {
        const val KEY = "quick_reactions"
        const val SEP = "\n"
    }
}
