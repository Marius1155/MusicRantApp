package app.musicrant.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.catalog.CatalogListKind
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.catalog.cardPage
import app.musicrant.feature.detail.DetailExtras
import app.musicrant.feature.detail.DetailRail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class GenreUiState(
    val title: String,
    val loading: Boolean = true,
    val topSongs: DetailRail? = null,
    val extras: DetailExtras = DetailExtras(),
)

/** Loads a genre's headline lists: its best-rated albums, tracks and artists. */
class GenreViewModel(
    private val catalog: CatalogRepository,
    private val genreId: Long,
    initialTitle: String,
) : ViewModel() {

    private val _ui = MutableStateFlow(GenreUiState(title = initialTitle))
    val ui: StateFlow<GenreUiState> = _ui.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
          coroutineScope {
            // The name may arrive from the tapped chip already; refresh it from the server anyway
            // so a genre opened from a stale card still shows the right title.
            runCatching { catalog.genre(genreId) }.getOrNull()?.let { genre ->
                _ui.value = _ui.value.copy(title = genre.title)
            }
            // All three lists at once: they're independent, and waiting for them in turn made
            // a big genre feel three times slower than it is.
            val songs = async { rail(CatalogListKind.GENRE_SONGS, "Top Tracks", size = 12) }
            val albums = async { rail(CatalogListKind.GENRE_PROJECTS, "Albums") }
            val artists = async { rail(CatalogListKind.GENRE_ARTISTS, "Artists") }
            val rails = listOfNotNull(albums.await(), artists.await())
            _ui.value = _ui.value.copy(loading = false, topSongs = songs.await(), extras = DetailExtras(rails))
          }
        }
    }

    private suspend fun rail(kind: CatalogListKind, title: String, size: Int = 10): DetailRail? {
        val source = CatalogListSource(kind, genreId, title)
        val page = runCatching { catalog.cardPage(source, limit = size) }.getOrNull() ?: return null
        if (page.cards.isEmpty()) return null
        return DetailRail(title, page.cards, seeAll = source.takeIf { page.total > page.cards.size })
    }
}
