package app.musicrant.feature.feed

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.feed.FeedRepository
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FollowingFeedUiState(
    val items: List<ReviewResponse> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val nextCursor: Long? = null,
    val hasMore: Boolean = false,
)

/** Reverse-chronological timeline of people the user follows (id-cursor paginated). */
class FollowingFeedViewModel(private val repo: FeedRepository) : ViewModel() {

    private val _ui = MutableStateFlow(FollowingFeedUiState())
    val ui: StateFlow<FollowingFeedUiState> = _ui.asStateFlow()

    init {
        reloadOnReconnect { load(refresh = false) }
        load(refresh = false)
        // Your own new posts and reviews go straight to the top (the server feed omits them).
        viewModelScope.launch {
            SessionEvents.events.collect { e ->
                when {
                    e is SessionEvent.PostCreated && e.post.parentId == null -> prepend(e.post)
                    // A video post on its way up: shown now, swapped for the real one (or
                    // dropped if it failed) when it's done.
                    e is SessionEvent.PostPending && e.post.parentId == null -> prepend(e.post)
                    e is SessionEvent.PostPendingDone -> _ui.update { st ->
                        val created = e.created
                        st.copy(items = if (created == null) st.items.filter { it.id != e.tempId }
                                        else st.items.filter { it.id != created.id }.map { if (it.id == e.tempId) created else it })
                    }
                }
            }
        }
    }

    fun load(refresh: Boolean) {
        _ui.update { it.copy(loading = it.items.isEmpty(), refreshing = refresh, error = null) }
        viewModelScope.launch {
            try {
                val page = repo.following(cursor = null)
                _ui.update {
                    it.copy(
                        loading = false, refreshing = false, items = page.items,
                        nextCursor = page.nextCursor, hasMore = page.nextCursor != null,
                    )
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, refreshing = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, refreshing = false, error = networkMessage()) }
            }
        }
    }

    /** Surface a just-created post at the top right away. */
    fun prepend(post: ReviewResponse) = _ui.update {
        if (it.items.any { p -> p.id == post.id }) it
        else it.copy(items = listOf(post) + it.items)
    }

    fun loadMore() {
        val cursor = _ui.value.nextCursor ?: return
        if (_ui.value.loadingMore) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = repo.following(cursor = cursor)
                _ui.update {
                    it.copy(
                        loadingMore = false, items = (it.items + page.items).distinctBy { p -> p.id },
                        nextCursor = page.nextCursor, hasMore = page.nextCursor != null,
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false) }
            }
        }
    }
}
