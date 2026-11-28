package app.musicrant.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.catalog.cardPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CatalogListState(
    val cards: List<CardData> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null,
)

/** Pages one related list (the "see all" behind a rail's arrow) by offset until the server runs out. */
class CatalogListViewModel(
    private val catalog: CatalogRepository,
    private val source: CatalogListSource,
) : ViewModel() {

    private val _state = MutableStateFlow(CatalogListState())
    val state: StateFlow<CatalogListState> = _state.asStateFlow()

    init {
        loadMore()
    }

    fun loadMore() {
        val current = _state.value
        if (current.loadingMore || !current.hasMore) return
        _state.value = current.copy(loadingMore = true, error = null)
        viewModelScope.launch {
            runCatching { catalog.cardPage(source, limit = PAGE_SIZE, offset = current.cards.size) }
                .onSuccess { page ->
                    val cards = current.cards + page.cards
                    _state.value = CatalogListState(
                        cards = cards,
                        loading = false,
                        loadingMore = false,
                        hasMore = page.cards.size == PAGE_SIZE && cards.size < page.total,
                    )
                }
                .onFailure {
                    _state.value = current.copy(
                        loading = false,
                        loadingMore = false,
                        error = if (current.cards.isEmpty()) "Couldn't load this list." else null,
                    )
                }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
