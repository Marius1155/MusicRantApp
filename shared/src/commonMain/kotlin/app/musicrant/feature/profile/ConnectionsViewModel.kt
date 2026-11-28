package app.musicrant.feature.profile

import app.musicrant.core.offline.networkMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.profile.ConnectionUser
import app.musicrant.data.profile.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionsUiState(
    val items: List<ConnectionUser> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val nextCursor: Long? = null,
    val busy: Set<Long> = emptySet(),
)

/** A followers or following list with per-row follow/unfollow. */
class ConnectionsViewModel(
    private val repo: ProfileRepository,
    private val userId: Long,
    private val showFollowers: Boolean,
) : ViewModel() {

    private val _ui = MutableStateFlow(ConnectionsUiState())
    val ui: StateFlow<ConnectionsUiState> = _ui.asStateFlow()

    val title: String = if (showFollowers) "Followers" else "Following"

    init {
        load()
    }

    private suspend fun fetch(cursor: Long?) =
        if (showFollowers) repo.followers(userId, cursor) else repo.following(userId, cursor)

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val page = fetch(null)
                _ui.update { it.copy(loading = false, items = page.items, nextCursor = page.nextCursor) }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = networkMessage()) }
            }
        }
    }

    fun loadMore() {
        val cursor = _ui.value.nextCursor ?: return
        if (_ui.value.loadingMore) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = fetch(cursor)
                _ui.update { it.copy(loadingMore = false, items = (it.items + page.items).distinctBy { u -> u.id }, nextCursor = page.nextCursor) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun toggleFollow(targetId: Long) {
        val current = _ui.value.items.firstOrNull { it.id == targetId } ?: return
        if (targetId in _ui.value.busy) return
        val target = !current.isFollowing
        _ui.update { st ->
            st.copy(
                busy = st.busy + targetId,
                items = st.items.map { if (it.id == targetId) it.copy(isFollowing = target) else it },
            )
        }
        viewModelScope.launch {
            try {
                if (target) repo.follow(targetId) else repo.unfollow(targetId)
                _ui.update { it.copy(busy = it.busy - targetId) }
            } catch (e: Throwable) {
                _ui.update { st ->
                    st.copy(
                        busy = st.busy - targetId,
                        items = st.items.map { if (it.id == targetId) it.copy(isFollowing = current.isFollowing) else it },
                    )
                }
            }
        }
    }
}
