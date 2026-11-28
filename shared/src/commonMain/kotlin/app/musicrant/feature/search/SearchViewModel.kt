package app.musicrant.feature.search

import app.musicrant.core.offline.networkMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.search.BrowseResponse
import app.musicrant.data.search.SearchRepository
import app.musicrant.data.search.UserSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchCategory { MUSIC, USERS, POSTS }

enum class SearchMode { BROWSE, RECENTS, RESULTS }

data class SearchUiState(
    val query: String = "",
    val focused: Boolean = false,
    // Sticky: entering search stays in search until the user taps the clear (X) button, so
    // scrolling/blurring (which drops focus) doesn't kick them back to Browse.
    val searchActive: Boolean = false,
    val category: SearchCategory = SearchCategory.MUSIC,
    val loading: Boolean = false,
    val error: String? = null,
    val musicResults: List<CardData> = emptyList(),
    val userResults: List<UserSearchResult> = emptyList(),
    val postResults: List<ReviewResponse> = emptyList(),
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val browse: BrowseResponse? = null,
    val browseLoading: Boolean = false,
) {
    val mode: SearchMode
        // Idle shows Browse. Tapping the field switches to your history (and stays there while
        // you scroll, since scrolling drops focus), and typing switches to results.
        get() = when {
            query.isNotBlank() -> SearchMode.RESULTS
            searchActive -> SearchMode.RECENTS
            else -> SearchMode.BROWSE
        }
}

private const val DEBOUNCE_MS = 300L

class SearchViewModel(
    private val search: SearchRepository,
    private val catalog: CatalogRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(SearchUiState())
    val ui: StateFlow<SearchUiState> = _ui.asStateFlow()

    val recentQueries get() = search.recentQueries
    val recentObjects get() = search.recentObjects

    private var searchJob: Job? = null
    private var offset = 0

    init {
        loadBrowse()
    }

    fun loadBrowse() {
        if (_ui.value.browse != null) return
        _ui.update { it.copy(browseLoading = true) }
        viewModelScope.launch {
            val result = runCatching { catalog.browse() }.getOrNull()
            _ui.update { it.copy(browse = result, browseLoading = false) }
        }
    }

    fun onFocusChange(focused: Boolean) = _ui.update {
        it.copy(focused = focused, searchActive = it.searchActive || focused)
    }

    fun onCategory(category: SearchCategory) {
        if (category == _ui.value.category) return
        _ui.update { it.copy(category = category) }
        if (_ui.value.query.isNotBlank()) runSearch(_ui.value.query)
    }

    fun onQueryChange(value: String) {
        _ui.update { it.copy(query = value, searchActive = true) }
        searchJob?.cancel()
        if (value.isBlank()) {
            _ui.update { it.copy(loading = false, error = null) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            runSearch(value)
        }
    }

    /** Explicit submit (keyboard search) records the query in history. */
    fun submit() {
        val q = _ui.value.query.trim()
        if (q.isNotBlank()) {
            search.recordQuery(q)
            runSearch(q)
        }
    }

    fun applyRecentQuery(q: String) {
        _ui.update { it.copy(query = q, searchActive = true) }
        search.recordQuery(q)
        runSearch(q)
    }

    fun recordObjectTap(card: CardData) = search.recordObject(card)
    fun refreshRecentImage(contentType: String, id: Long, imageUrl: String?) = search.refreshObjectImage(contentType, id, imageUrl)

    fun clearQuery() {
        searchJob?.cancel()
        _ui.update {
            it.copy(query = "", searchActive = false, focused = false, loading = false, error = null, musicResults = emptyList(), userResults = emptyList(), postResults = emptyList())
        }
    }

    fun clearRecentQueries() = search.clearQueries()
    fun clearRecentObjects() = search.clearObjects()

    private fun runSearch(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        searchJob?.cancel()
        offset = 0
        searchJob = viewModelScope.launch {
            _ui.update {
                it.copy(
                    loading = true, error = null, hasMore = false,
                    musicResults = emptyList(), userResults = emptyList(), postResults = emptyList(),
                )
            }
            fetchPage(q, append = false)
        }
    }

    /** Load the next page of the active category (infinite scroll). */
    fun loadMore() {
        val s = _ui.value
        if (s.loading || s.loadingMore || !s.hasMore || s.query.isBlank()) return
        searchJob = viewModelScope.launch {
            _ui.update { it.copy(loadingMore = true) }
            fetchPage(s.query.trim(), append = true)
        }
    }

    private suspend fun fetchPage(q: String, append: Boolean) {
        try {
            when (_ui.value.category) {
                SearchCategory.MUSIC -> {
                    val page = search.searchMusic(q, offset)
                    offset += page.items.size
                    _ui.update {
                        it.copy(
                            loading = false, loadingMore = false, hasMore = page.hasMore,
                            musicResults = if (append) it.musicResults + page.items else page.items,
                        )
                    }
                }
                SearchCategory.USERS -> {
                    val page = search.searchUsers(q, offset)
                    offset += page.items.size
                    _ui.update {
                        it.copy(
                            loading = false, loadingMore = false, hasMore = page.hasMore,
                            userResults = if (append) it.userResults + page.items else page.items,
                        )
                    }
                }
                SearchCategory.POSTS -> {
                    val page = search.searchPosts(q, offset)
                    offset += page.items.size
                    _ui.update {
                        it.copy(
                            loading = false, loadingMore = false, hasMore = page.hasMore,
                            postResults = if (append) (it.postResults + page.items).distinctBy { p -> p.id } else page.items,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e // a superseded/interrupted search isn't an error; don't surface it
        } catch (e: ApiException) {
            _ui.update { it.copy(loading = false, loadingMore = false, error = e.message) }
        } catch (e: Throwable) {
            _ui.update { it.copy(loading = false, loadingMore = false, error = networkMessage()) }
        }
    }
}
