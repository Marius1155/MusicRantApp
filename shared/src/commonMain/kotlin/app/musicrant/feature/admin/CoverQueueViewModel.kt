package app.musicrant.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminCover
import app.musicrant.data.admin.AdminRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CoverQueueUiState(
    val loading: Boolean = true,
    val covers: List<AdminCover> = emptyList(),
    val total: Int = 0,
    /** id of the cover currently being acted on, so only its buttons spin */
    val working: Long? = null,
    val message: String? = null,
    val error: String? = null,
)

/**
 * The pending-cover queue. Decisions are optimistic: the row leaves the list as soon as the
 * call succeeds, and the whole queue reloads if the server disagreed.
 */
class CoverQueueViewModel(private val repo: AdminRepository) : ViewModel() {

    private val _ui = MutableStateFlow(CoverQueueUiState())
    val ui: StateFlow<CoverQueueUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            runCatching { repo.pendingCovers() }
                .onSuccess { page ->
                    _ui.update {
                        it.copy(loading = false, covers = page.items, total = page.total, error = null)
                    }
                }
                .onFailure {
                    _ui.update { it.copy(loading = false, error = "Couldn't load the cover queue.") }
                }
        }
    }

    fun approve(coverId: Long) = act(coverId, "Cover approved.") { repo.approveCover(coverId) }

    fun disapprove(coverId: Long) = act(coverId, "Cover rejected.") { repo.disapproveCover(coverId) }

    /**
     * Reject this submission and put the admin's own artwork live instead ([square] comes from
     * the cropper, so the queue never sits in a half-finished "replacing" state).
     */
    fun replace(cover: AdminCover, square: ByteArray) {
        if (_ui.value.working != null) return
        viewModelScope.launch {
            _ui.update { it.copy(working = cover.id, error = null, message = null) }
            runCatching { repo.replaceCover(cover.id, cover.objectId, square) }
                .onSuccess { drop(cover.id, "Replaced with your image.") }
                .onFailure { e -> fail(e, "Couldn't replace that cover.") }
        }
    }

    private fun act(coverId: Long, done: String, call: suspend () -> Unit) {
        if (_ui.value.working != null) return
        _ui.update { it.copy(working = coverId, error = null, message = null) }
        viewModelScope.launch {
            runCatching { call() }
                .onSuccess { drop(coverId, done) }
                .onFailure { e -> fail(e, "That didn't go through.") }
        }
    }

    private fun drop(coverId: Long, message: String) {
        _ui.update { st ->
            st.copy(
                covers = st.covers.filterNot { it.id == coverId },
                total = (st.total - 1).coerceAtLeast(0),
                working = null,
                message = message,
            )
        }
    }

    private fun fail(e: Throwable, fallback: String) {
        _ui.update { it.copy(working = null, error = e.message?.takeIf { m -> m.isNotBlank() } ?: fallback) }
        load()
    }

    fun clearMessages() = _ui.update { it.copy(message = null, error = null) }
}
