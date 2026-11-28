package app.musicrant.feature.notifications

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.notification.NotificationRepository
import app.musicrant.data.notification.NotificationResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The tabs across the top of the activity centre. */
enum class NotificationFilter(val label: String, val types: Set<String>?) {
    ALL("All", null),
    MENTIONS("Mentions", setOf("mention", "reply")),
    LIKES("Likes", setOf("like", "repost")),
    FOLLOWS("Follows", setOf("follow")),
}

data class NotificationsUiState(
    val items: List<NotificationResponse> = emptyList(),
    val refreshing: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val total: Int = 0,
    val filter: NotificationFilter = NotificationFilter.ALL,
) {
    /** Filtering is local: the feed is small and paged, and the server has no type filter. */
    val visible: List<NotificationResponse>
        get() = filter.types?.let { types -> items.filter { it.type in types } } ?: items

    val unreadCount: Int get() = items.count { !it.isRead }
}

class NotificationsViewModel(private val repo: NotificationRepository) : ViewModel() {

    private val _ui = MutableStateFlow(NotificationsUiState())
    val ui: StateFlow<NotificationsUiState> = _ui.asStateFlow()

    val hasMore: Boolean get() = _ui.value.items.size < _ui.value.total

    /**
     * Opening the activity centre: fetch the latest, then mark everything read on the server.
     * This visit still shows what was new (the fetched copies keep their unread look); the next
     * visit shows them read.
     */
    init {
        reloadOnReconnect { load() }
    }

    fun onEnter() {
        _ui.update { it.copy(loading = it.items.isEmpty(), error = null) }
        viewModelScope.launch {
            try {
                val res = repo.list(offset = 0)
                _ui.update { it.copy(loading = false, items = res.items, total = res.total) }
                if (res.items.any { !it.isRead }) runCatching { repo.markAllRead() }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = networkMessage("Couldn't load notifications.")) }
            }
        }
    }

    fun load() {
        _ui.update { it.copy(loading = it.items.isEmpty(), error = null) }
        viewModelScope.launch {
            try {
                val res = repo.list(offset = 0)
                _ui.update { it.copy(loading = false, items = res.items, total = res.total) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = networkMessage("Couldn't load notifications.")) }
            }
        }
    }

    fun refresh() {
        if (_ui.value.refreshing) return
        _ui.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            runCatching { repo.list(offset = 0) }
                .onSuccess { res -> _ui.update { it.copy(refreshing = false, items = res.items, total = res.total, error = null) } }
                .onFailure { _ui.update { it.copy(refreshing = false) } }
        }
    }

    fun setFilter(filter: NotificationFilter) = _ui.update { it.copy(filter = filter) }

    fun loadMore() {
        if (_ui.value.loadingMore || !hasMore) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val res = repo.list(offset = _ui.value.items.size)
                _ui.update { it.copy(loadingMore = false, items = (it.items + res.items).distinctBy { n -> n.id }, total = res.total) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false) }
            }
        }
    }
}
