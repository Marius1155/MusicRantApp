package app.musicrant.feature.profile.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import app.musicrant.core.network.ApiException
import app.musicrant.data.profile.FavoriteCategory
import app.musicrant.data.profile.FavoriteKind
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.search.SearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A favourite, or a search result that could become one, as a row shows it. */
data class FavoritePick(
    val objectId: Long,
    val title: String,
    val subtitle: String = "",
    val image: String? = null,
)

data class FavoritesEditorState(
    val loading: Boolean = true,
    val error: String? = null,
    val kind: FavoriteKind = FavoriteKind.Artists,
    /** Each category's picks in rank order. */
    val picks: Map<FavoriteKind, List<FavoritePick>> = emptyMap(),
    val query: String = "",
    val searching: Boolean = false,
    val results: List<FavoritePick> = emptyList(),
) {
    val current: List<FavoritePick> get() = picks[kind].orEmpty()
    val full: Boolean get() = current.size >= FavoriteKind.MAX
}

/**
 * Editing your profile favourites: seven categories, up to ten each, ranked by their order.
 * Every change is shown at once and saved as the whole category (the newest save wins).
 */
class FavoritesEditorViewModel(
    private val profiles: ProfileRepository,
    private val search: SearchRepository,
    private val userId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(FavoritesEditorState())
    val ui: StateFlow<FavoritesEditorState> = _ui.asStateFlow()

    private val saves = mutableMapOf<FavoriteKind, Job>()
    private var searchJob: Job? = null

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val favorites = profiles.profile(userId).favorites
                _ui.update { it.copy(loading = false, picks = favorites.toPicks()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = (e as? ApiException)?.message ?: "Couldn't load your favorites.") }
            }
        }
    }

    fun selectKind(kind: FavoriteKind) {
        if (kind == _ui.value.kind) return
        searchJob?.cancel()
        _ui.update { it.copy(kind = kind, query = "", results = emptyList(), searching = false) }
    }

    fun setQuery(query: String) {
        _ui.update { it.copy(query = query) }
        searchJob?.cancel()
        val q = query.trim()
        if (q.isEmpty()) {
            _ui.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        val kind = _ui.value.kind
        _ui.update { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            delay(300)  // wait for a pause in typing
            try {
                val found = find(kind, q)
                _ui.update { it.copy(results = found, searching = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _ui.update { it.copy(results = emptyList(), searching = false, error = (e as? ApiException)?.message ?: "Search didn't work. Try again.") }
            }
        }
    }

    fun add(pick: FavoritePick) {
        val s = _ui.value
        if (s.full || s.current.any { it.objectId == pick.objectId }) return
        commit(s.kind, s.current + pick)
    }

    fun remove(objectId: Long) {
        val s = _ui.value
        commit(s.kind, s.current.filterNot { it.objectId == objectId })
    }

    /** Moves a pick up ([by] < 0) or down the ranking. */
    fun move(objectId: Long, by: Int) {
        val s = _ui.value
        val from = s.current.indexOfFirst { it.objectId == objectId }
        val to = from + by
        if (from < 0 || to !in s.current.indices) return
        commit(s.kind, s.current.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun dismissError() = _ui.update { it.copy(error = null) }

    private fun commit(kind: FavoriteKind, list: List<FavoritePick>) {
        _ui.update { it.copy(picks = it.picks + (kind to list), error = null) }
        saves[kind]?.cancel()
        saves[kind] = viewModelScope.launch {
            try {
                profiles.setFavorites(kind.contentType, list.map { it.objectId })
                // Profiles already open (yours, in its tab) pick the change up.
                SessionEvents.emit(SessionEvent.ProfileChanged(userId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _ui.update { it.copy(error = (e as? ApiException)?.message ?: "Couldn't save that. Check your connection.") }
                // Back to what the server really has.
                runCatching { profiles.profile(userId).favorites }
                    .onSuccess { fresh -> _ui.update { it.copy(picks = fresh.toPicks()) } }
            }
        }
    }

    private suspend fun find(kind: FavoriteKind, q: String): List<FavoritePick> = when (kind) {
        FavoriteKind.Artists -> search.searchArtists(q).items.map {
            FavoritePick(it.id, it.name, image = it.picture.ifBlank { null })
        }
        FavoriteKind.Projects -> search.searchProjects(q).items.map { p ->
            FavoritePick(p.id, p.title, p.artists.joinToString { it.name }, p.cover?.image)
        }
        FavoriteKind.Songs -> search.searchSongs(q).items.map { s ->
            FavoritePick(s.id, s.title, s.artists.joinToString { it.name }, s.cover?.image)
        }
        FavoriteKind.MusicVideos -> search.searchMusicVideos(q).items.map {
            FavoritePick(it.id, it.title, it.releaseDate.take(4), it.thumbnail)
        }
        FavoriteKind.Performances -> search.searchPerformances(q).items.map {
            FavoritePick(it.id, it.title, it.releaseDate.take(4), it.thumbnail)
        }
        // A cover is picked through its album; the favourite is the cover itself.
        FavoriteKind.Covers -> search.searchProjects(q).items.mapNotNull { p ->
            p.cover?.let { c -> FavoritePick(c.id, p.title, p.artists.joinToString { it.name }, c.image) }
        }
        FavoriteKind.Events -> search.searchEvents(q).items.map {
            FavoritePick(it.id, it.name, listOfNotNull(it.date, it.location).joinToString(" · "), it.picture)
        }
    }
}

private fun List<FavoriteCategory>.toPicks(): Map<FavoriteKind, List<FavoritePick>> =
    mapNotNull { cat ->
        val kind = FavoriteKind.of(cat.contentType) ?: return@mapNotNull null
        kind to cat.items.map { item ->
            FavoritePick(item.objectId, item.`object`.title, item.`object`.artists.joinToString { it.name }, item.`object`.image)
        }
    }.toMap()
