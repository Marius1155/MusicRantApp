package app.musicrant.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.catalog.ArtistSummary
import app.musicrant.data.catalog.EventSeriesSummary
import app.musicrant.data.catalog.EventSummary
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.search.SearchRepository
import app.musicrant.data.video.MusicVideoCreateRequest
import app.musicrant.data.video.PerformanceCreateRequest
import app.musicrant.data.video.VideoRepository
import app.musicrant.data.video.YoutubeResolveResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CatalogStep { CHOOSE, URL, MUSIC_VIDEO, PERFORMANCE }

/** How the optional event / series is provided on a performance. */
enum class LinkMode { NONE, SELECT, CREATE }

/** ['A', 'B', 'C'] -> "A, B & C", matching how the server joins names into a title. */
fun joinNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names.first()
    else -> "${names.dropLast(1).joinToString(", ")} & ${names.last()}"
}

data class AddCatalogUiState(
    val step: CatalogStep = CatalogStep.CHOOSE,
    val isPerformance: Boolean = false,
    val url: String = "",
    val resolving: Boolean = false,
    val resolveError: String? = null,
    val resolved: YoutubeResolveResponse? = null,
    val songs: List<SongSummary> = emptyList(),
    val title: String = "",
    // performance-only
    val artists: List<ArtistSummary> = emptyList(),
    val eventMode: LinkMode = LinkMode.NONE,
    val selectedEvent: EventSummary? = null,
    val eventName: String = "",
    val eventDate: String = "",
    val eventType: String = "OTHER",
    val eventLocation: String = "",
    val seriesMode: LinkMode = LinkMode.NONE,
    val selectedSeries: EventSeriesSummary? = null,
    val seriesName: String = "",
    val submitting: Boolean = false,
    val submitError: String? = null,
    val createdType: String? = null,   // "music_videos" | "performance_videos"
    val createdId: Long? = null,
) {
    /** Single-song videos take the song's own title; only multi-song titles are editable. */
    val titleEditable: Boolean get() = songs.size > 1
    val effectiveTitle: String get() = if (songs.size == 1) songs.first().title else title

    /** The event name that ends up in a performance title, whichever way it's provided. */
    val eventLabel: String?
        get() = when (eventMode) {
            LinkMode.NONE -> null
            LinkMode.SELECT -> selectedEvent?.name
            LinkMode.CREATE -> eventName.trim().ifBlank { null }
        }

    /**
     * The title as it will land in the catalog, so the import preview matches what the server
     * builds. Blank until enough is picked to form one.
     */
    val previewTitle: String
        get() = if (!isPerformance) {
            if (songs.isEmpty()) "" else effectiveTitle
        } else if (songs.isEmpty() || artists.isEmpty()) {
            ""
        } else {
            val base = "${joinNames(artists.map { it.name })} performing ${joinNames(songs.map { it.title })}"
            eventLabel?.let { "$base ($it)" } ?: base
        }

    val previewSubtitle: String
        get() = if (!isPerformance) {
            val names = songs.flatMap { s -> s.artists.map { a -> a.name } }.filter { it.isNotBlank() }.distinct()
            listOfNotNull("Music video", joinNames(names).ifBlank { null }).joinToString(" · ")
        } else {
            listOfNotNull("Performance", eventLabel).joinToString(" · ")
        }

    /** What's still missing, shown in the submit bar so the disabled button is never a mystery. */
    val hint: String?
        get() = when {
            !isPerformance && songs.isEmpty() -> "Pick the song this video is for"
            !isPerformance && effectiveTitle.isBlank() -> "Give this video a title"
            isPerformance && artists.isEmpty() -> "Add who's performing"
            isPerformance && songs.isEmpty() -> "Add what they performed"
            isPerformance && eventMode == LinkMode.SELECT && selectedEvent == null -> "Choose the event"
            isPerformance && eventMode == LinkMode.CREATE && eventName.isBlank() -> "Name the event"
            isPerformance && eventMode == LinkMode.CREATE && eventDate.isBlank() -> "Date the event"
            isPerformance && eventMode == LinkMode.CREATE && seriesMode == LinkMode.SELECT && selectedSeries == null ->
                "Choose the series"
            isPerformance && eventMode == LinkMode.CREATE && seriesMode == LinkMode.CREATE && seriesName.isBlank() ->
                "Name the series"
            else -> null
        }

    val canSubmit: Boolean
        get() = if (!isPerformance) {
            songs.isNotEmpty() && effectiveTitle.isNotBlank()
        } else {
            songs.isNotEmpty() && artists.isNotEmpty() && eventValid
        }

    private val eventValid: Boolean
        get() = when (eventMode) {
            LinkMode.NONE -> true
            LinkMode.SELECT -> selectedEvent != null
            LinkMode.CREATE -> eventName.isNotBlank() && eventDate.isNotBlank() && seriesValid
        }

    private val seriesValid: Boolean
        get() = when (seriesMode) {
            LinkMode.NONE -> true
            LinkMode.SELECT -> selectedSeries != null
            LinkMode.CREATE -> seriesName.isNotBlank()
        }
}

class AddCatalogViewModel(
    private val videoRepo: VideoRepository,
    private val searchRepo: SearchRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(AddCatalogUiState())
    val ui: StateFlow<AddCatalogUiState> = _ui.asStateFlow()

    fun choose(performance: Boolean) =
        _ui.update { it.copy(isPerformance = performance, step = CatalogStep.URL, resolveError = null) }

    fun onUrlChange(v: String) = _ui.update { it.copy(url = v, resolveError = null) }

    fun resolve() {
        val url = _ui.value.url.trim()
        if (url.isEmpty() || _ui.value.resolving) return
        _ui.update { it.copy(resolving = true, resolveError = null) }
        viewModelScope.launch {
            try {
                val r = videoRepo.resolve(url)
                _ui.update { st ->
                    if (r.existingType != null) {
                        st.copy(resolving = false, resolved = r)  // screen shows "already added"
                    } else {
                        st.copy(
                            resolving = false, resolved = r, title = r.title,
                            step = if (st.isPerformance) CatalogStep.PERFORMANCE else CatalogStep.MUSIC_VIDEO,
                        )
                    }
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(resolving = false, resolveError = messageOf(e, "Couldn't read that link.")) }
            }
        }
    }

    fun addSong(s: SongSummary) = _ui.update {
        if (it.songs.any { x -> x.id == s.id }) it else it.copy(songs = it.songs + s)
    }
    fun removeSong(id: Long) = _ui.update { it.copy(songs = it.songs.filterNot { s -> s.id == id }) }

    fun addArtist(a: ArtistSummary) = _ui.update {
        if (it.artists.any { x -> x.id == a.id }) it else it.copy(artists = it.artists + a)
    }
    fun removeArtist(id: Long) = _ui.update { it.copy(artists = it.artists.filterNot { a -> a.id == id }) }

    fun onTitleChange(v: String) = _ui.update { it.copy(title = v) }

    fun setEventMode(m: LinkMode) = _ui.update {
        it.copy(eventMode = m, selectedEvent = null,
            seriesMode = if (m == LinkMode.CREATE) it.seriesMode else LinkMode.NONE)
    }
    fun selectEvent(e: EventSummary) = _ui.update { it.copy(selectedEvent = e) }
    fun clearEvent() = _ui.update { it.copy(selectedEvent = null) }
    fun onEventNameChange(v: String) = _ui.update { it.copy(eventName = v) }
    fun onEventDateChange(v: String) = _ui.update { it.copy(eventDate = v) }
    fun onEventTypeChange(v: String) = _ui.update { it.copy(eventType = v) }
    fun onEventLocationChange(v: String) = _ui.update { it.copy(eventLocation = v) }

    fun setSeriesMode(m: LinkMode) = _ui.update { it.copy(seriesMode = m, selectedSeries = null) }
    fun selectSeries(s: EventSeriesSummary) = _ui.update { it.copy(selectedSeries = s) }
    fun clearSeries() = _ui.update { it.copy(selectedSeries = null) }
    fun onSeriesNameChange(v: String) = _ui.update { it.copy(seriesName = v) }

    suspend fun searchSongs(q: String): List<SongSummary> = searchRepo.searchSongs(q).items
    suspend fun searchArtists(q: String): List<ArtistSummary> = searchRepo.searchArtists(q).items
    suspend fun searchEvents(q: String): List<EventSummary> = searchRepo.searchEvents(q).items
    suspend fun searchEventSeries(q: String): List<EventSeriesSummary> = searchRepo.searchEventSeries(q).items

    /**
     * Clears the flow once the caller has navigated to what was created. The ViewModel outlives
     * this screen (it's session-scoped), so without this the stale createdId would bounce you
     * straight back into the entry you added last time you were here.
     */
    fun reset() {
        _ui.value = AddCatalogUiState()
    }

    fun submit() {
        val st = _ui.value
        val r = st.resolved ?: return
        if (!st.canSubmit || st.submitting) return
        _ui.update { it.copy(submitting = true, submitError = null) }
        viewModelScope.launch {
            try {
                if (!st.isPerformance) {
                    val created = videoRepo.createMusicVideo(
                        MusicVideoCreateRequest(
                            youtubeId = r.youtubeId, youtubeUrl = r.youtubeUrl, title = st.effectiveTitle,
                            releaseDate = r.releaseDate, durationMs = r.durationMs,
                            songIds = st.songs.map { s -> s.id },
                        )
                    )
                    _ui.update { it.copy(submitting = false, createdType = "music_videos", createdId = created.id) }
                } else {
                    val created = videoRepo.createPerformance(
                        PerformanceCreateRequest(
                            youtubeId = r.youtubeId, youtubeUrl = r.youtubeUrl,
                            releaseDate = r.releaseDate, durationMs = r.durationMs,
                            songIds = st.songs.map { s -> s.id }, artistIds = st.artists.map { a -> a.id },
                            eventId = if (st.eventMode == LinkMode.SELECT) st.selectedEvent?.id else null,
                            eventName = if (st.eventMode == LinkMode.CREATE) st.eventName.trim() else null,
                            eventDate = if (st.eventMode == LinkMode.CREATE) st.eventDate.trim().ifBlank { null } else null,
                            eventType = if (st.eventMode == LinkMode.CREATE) st.eventType else null,
                            eventLocation = if (st.eventMode == LinkMode.CREATE) st.eventLocation.trim().ifBlank { null } else null,
                            eventSeriesId = if (st.eventMode == LinkMode.CREATE && st.seriesMode == LinkMode.SELECT) st.selectedSeries?.id else null,
                            eventSeriesName = if (st.eventMode == LinkMode.CREATE && st.seriesMode == LinkMode.CREATE) st.seriesName.trim().ifBlank { null } else null,
                        )
                    )
                    _ui.update { it.copy(submitting = false, createdType = "performance_videos", createdId = created.id) }
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(submitting = false, submitError = messageOf(e, "Couldn't add that. Try again.")) }
            }
        }
    }

    private fun messageOf(e: Throwable, fallback: String): String = e.message?.takeIf { it.isNotBlank() } ?: fallback
}
