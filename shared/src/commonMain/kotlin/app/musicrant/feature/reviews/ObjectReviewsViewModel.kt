package app.musicrant.feature.reviews

import app.musicrant.core.offline.networkMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.review.ReviewFilters
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class ReviewsUiState(
    val sort: String = "popular",
    val filters: ReviewFilters = ReviewFilters(),
    val items: List<ReviewResponse> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val nextCursor: Int? = null,
)

val REVIEW_SORTS = listOf("popular", "recent", "oldest", "highest", "lowest")

class ObjectReviewsViewModel(
    private val catalog: CatalogRepository,
    private val contentType: String,
    val objectId: Long,
    initialTopic: String? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        ReviewsUiState(filters = ReviewFilters(topics = setOfNotNull(initialTopic))),
    )
    val ui: StateFlow<ReviewsUiState> = _ui.asStateFlow()

    private var job: Job? = null

    init {
        reload()
    }

    fun setSort(sort: String) {
        if (sort == _ui.value.sort) return
        _ui.update { it.copy(sort = sort) }
        reload()
    }

    fun setFilters(filters: ReviewFilters) {
        if (filters == _ui.value.filters) return
        _ui.update { it.copy(filters = filters) }
        reload()
    }

    fun reload() {
        _ui.update { it.copy(loading = true, loadingMore = false, error = null, items = emptyList(), nextCursor = null) }
        // A newer sort/filter supersedes whatever is still loading, so an older, slower
        // response can't land on top of it.
        job?.cancel()
        job = viewModelScope.launch { fetch(cursor = 0, append = false) }
    }

    fun loadMore() {
        val cursor = _ui.value.nextCursor ?: return
        if (_ui.value.loadingMore) return
        _ui.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch { fetch(cursor = cursor, append = true) }
    }

    private suspend fun fetch(cursor: Int, append: Boolean) {
        try {
            val res = catalog.objectReviews(contentType, objectId, _ui.value.sort, cursor, _ui.value.filters)
            _ui.update {
                it.copy(
                    loading = false,
                    loadingMore = false,
                    items = if (append) (it.items + res.items).distinctBy { r -> r.id } else res.items,
                    nextCursor = res.nextCursor,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _ui.update { it.copy(loading = false, loadingMore = false, error = e.message) }
        } catch (e: Throwable) {
            _ui.update { it.copy(loading = false, loadingMore = false, error = networkMessage()) }
        }
    }
}
