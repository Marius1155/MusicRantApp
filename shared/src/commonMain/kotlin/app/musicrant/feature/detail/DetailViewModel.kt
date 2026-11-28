package app.musicrant.feature.detail

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.core.platform.AudioPlayer
import app.musicrant.data.catalog.ArtistDetail
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogDetail
import app.musicrant.data.catalog.CatalogListKind
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.CoverDetail
import app.musicrant.data.catalog.EventDetail
import app.musicrant.data.catalog.EventSeriesDetail
import app.musicrant.data.catalog.MusicVideoDetail
import app.musicrant.data.catalog.PerformanceDetail
import app.musicrant.data.catalog.ProjectDetail
import app.musicrant.data.catalog.SongDetail
import app.musicrant.data.catalog.cardPage
import app.musicrant.data.catalog.colors
import app.musicrant.data.catalog.toCard
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import app.musicrant.data.review.MyReviewResponse
import app.musicrant.data.review.ReviewRepository
import app.musicrant.ui.components.PostMutations
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

sealed interface DetailState {
    data object Loading : DetailState
    data class Error(val message: String) : DetailState
    data class Loaded(val detail: CatalogDetail) : DetailState
}

/**
 * One horizontal carousel at the bottom of a detail page. [seeAll] is set only when the list has
 * more entries than the rail shows, and drives the "›" that opens the full paginated page.
 */
data class DetailRail(
    val title: String,
    val cards: List<CardData>,
    val seeAll: CatalogListSource? = null,
)

/**
 * Everything a detail page shows below its own payload. Loaded after the detail itself, each rail
 * guarded on its own, so a slow or failing related list never delays or breaks the page.
 */
data class DetailExtras(
    val rails: List<DetailRail> = emptyList(),
    /** List-style rows ("Top Tracks", "Tracks Performed") shown above the rails. */
    val trackRail: DetailRail? = null,
)

/** How many entries a rail shows before it defers to its full page. */
private const val RAIL_SIZE = 10
private const val TRACK_RAIL_SIZE = 12

class DetailViewModel(
    private val catalog: CatalogRepository,
    private val contentType: String,
    private val id: Long,
    /** Set where the viewer is signed in: drives the "your review" state on reviewable pages. */
    private val reviews: ReviewRepository? = null,
) : ViewModel() {

    private val _myReview = MutableStateFlow<MyReviewResponse?>(null)
    /** The viewer's current review of this page's object (null until loaded / not reviewable). */
    val myReview: StateFlow<MyReviewResponse?> = _myReview.asStateFlow()
    private var reviewKey: Pair<String, Long>? = null

    private val _state = MutableStateFlow<DetailState>(DetailState.Loading)
    val state: StateFlow<DetailState> = _state.asStateFlow()

    private val _extras = MutableStateFlow(DetailExtras())
    val extras: StateFlow<DetailExtras> = _extras.asStateFlow()

    /** Plays song previews from the tracklist/setlist. */
    val audio = AudioPlayer()

    init {
        reloadOnReconnect { load() }
        load()
        if (reviews != null) {
            viewModelScope.launch {
                // A review of this object posted from anywhere (the composer pushed on top).
                SessionEvents.events.collect { e ->
                    val post = when (e) {
                        is SessionEvent.PostCreated -> e.post
                        is SessionEvent.PostPendingDone -> e.created
                        else -> null
                    }
                    if (post != null && reviewKey == (post.contentType to post.objectId)) refreshMyReview()
                }
            }
            viewModelScope.launch {
                // Deleted from a card elsewhere (its thread, the reviews list): the previous
                // version may now be current, so ask rather than just clearing it.
                PostMutations.deleted.drop(1).collect { ids ->
                    if (_myReview.value?.review?.id in ids) refreshMyReview()
                }
            }
        }
    }

    fun refreshMyReview() {
        val repo = reviews ?: return
        val (ct, oid) = reviewKey ?: return
        viewModelScope.launch {
            runCatching { repo.myReview(ct, oid) }.onSuccess { _myReview.value = it }
        }
    }

    /** Deletes the viewer's current review from the page (the "already reviewed" prompt). */
    fun deleteMyReview(reviewId: Long) {
        val repo = reviews ?: return
        PostMutations.markDeleted(reviewId)
        viewModelScope.launch {
            runCatching { repo.delete(reviewId) }
            refreshMyReview()
        }
    }

    override fun onCleared() {
        audio.release()
    }

    fun load() {
        _state.value = DetailState.Loading
        viewModelScope.launch {
            try {
                val detail = catalog.detail(contentType, id)
                if (detail == null) {
                    _state.value = DetailState.Error("This type has no detail view.")
                    return@launch
                }
                // An artist page is mostly its Top Tracks. Publishing the header first and
                // dropping the tracks in a beat later made the whole page reflow under the
                // reader, so that one rail is awaited before the page appears at all.
                val trackRail = (detail as? CatalogDetail.Artist)?.let {
                    rail(CatalogListKind.ARTIST_SONGS, it.data.id, "Top Tracks", size = TRACK_RAIL_SIZE)
                }
                _state.value = DetailState.Loaded(detail)
                reviewTarget(detail)?.let { (ct, oid, _) ->
                    reviewKey = ct to oid
                    refreshMyReview()
                }
                loadExtras(detail, trackRail)
            } catch (e: ApiException) {
                _state.value = DetailState.Error(e.message)
            } catch (e: Throwable) {
                _state.value = DetailState.Error(networkMessage())
            }
        }
    }

    private fun loadExtras(detail: CatalogDetail, trackRail: DetailRail? = null) {
        // Seed with anything already loaded so the page doesn't flash it away and re-add it.
        _extras.value = DetailExtras(trackRail = trackRail)
        viewModelScope.launch {
            when (detail) {
                is CatalogDetail.Project -> loadProjectExtras(detail.data)
                is CatalogDetail.Song -> loadSongExtras(detail.data)
                is CatalogDetail.MusicVideo -> loadMusicVideoExtras(detail.data)
                is CatalogDetail.Performance -> loadPerformanceExtras(detail.data)
                is CatalogDetail.Artist -> loadArtistExtras(detail.data, trackRail)
                is CatalogDetail.Event -> loadEventExtras(detail.data)
                is CatalogDetail.EventSeries -> loadSeriesExtras(detail.data)
                is CatalogDetail.Cover -> loadCoverExtras(detail.data)
            }
        }
    }

    private suspend fun loadProjectExtras(project: ProjectDetail) = coroutineScope {
        val videos = async { rail(CatalogListKind.PROJECT_MUSIC_VIDEOS, project.id, "Music Videos") }
        val performances = async { rail(CatalogListKind.PROJECT_PERFORMANCES, project.id, "Performances") }
        val more = project.artists.sortedBy { it.position }.map { artist ->
            async { rail(CatalogListKind.ARTIST_PROJECTS, artist.id, "More by ${artist.name}", exclude = project.id) }
        }
        _extras.value = DetailExtras(
            listOfNotNull(videos.await(), performances.await()) + more.mapNotNull { it.await() },
        )
    }

    private suspend fun loadSongExtras(song: SongDetail) {
        val appearsOn = song.projects.map { it.toCard().copy(subtitle = releaseYear(it.releaseDate).orEmpty()) }
        // The page shows the first twelve versions from the song itself; a full preview may
        // mean there are more, and only the list endpoint knows (its total sets the arrow).
        val versions = if (song.alternativeVersions.size >= TRACK_RAIL_SIZE) {
            rail(CatalogListKind.SONG_VERSIONS, song.id, "Alternative Versions", size = TRACK_RAIL_SIZE)
        } else null
        _extras.value = DetailExtras(
            listOfNotNull(appearsOn.takeIf { it.isNotEmpty() }?.let { DetailRail("Appears On", it) }) +
                rails(
                    { rail(CatalogListKind.SONG_MUSIC_VIDEOS, song.id, "Music Videos") },
                    { rail(CatalogListKind.SONG_PERFORMANCES, song.id, "Performances") },
                ),
            trackRail = versions,
        )
    }

    private suspend fun loadMusicVideoExtras(mv: MusicVideoDetail) {
        val featuredOn = if (mv.numberOfSongs == 1) "Track Featured On" else "Tracks Featured On"
        _extras.value = DetailExtras(
            listOfNotNull(
                rail(CatalogListKind.MUSIC_VIDEO_PROJECTS, mv.id, featuredOn),
                rail(CatalogListKind.RELATED_MUSIC_VIDEOS, mv.id, "Related Music Videos"),
            ),
        )
    }

    private suspend fun loadPerformanceExtras(pv: PerformanceDetail) {
        val featuredOn = if (pv.numberOfSongs == 1) "Track Featured On" else "Tracks Featured On"
        _extras.value = DetailExtras(
            listOfNotNull(
                rail(CatalogListKind.PERFORMANCE_PROJECTS, pv.id, featuredOn),
                rail(CatalogListKind.RELATED_PERFORMANCES, pv.id, "Related Performances"),
            ),
        )
    }

    /** [trackRail] is already loaded by [load]; the rest fill in behind the visible page. */
    private suspend fun loadArtistExtras(artist: ArtistDetail, trackRail: DetailRail?) {
        val rails = rails(
            { rail(CatalogListKind.ARTIST_ALBUMS, artist.id, "Albums") },
            { rail(CatalogListKind.ARTIST_COMPILATIONS, artist.id, "Compilations & Live Albums") },
            { rail(CatalogListKind.ARTIST_SINGLES_EPS, artist.id, "Singles & EPs") },
            { rail(CatalogListKind.ARTIST_MUSIC_VIDEOS, artist.id, "Music Videos") },
            { rail(CatalogListKind.ARTIST_PERFORMANCES, artist.id, "Performances") },
            { rail(CatalogListKind.ARTIST_SIMILAR, artist.id, "Similar Artists") },
        )
        _extras.value = DetailExtras(rails, trackRail)
    }

    private suspend fun loadEventExtras(event: EventDetail) {
        coroutineScope {
            val tracks = async { rail(CatalogListKind.EVENT_SONGS, event.id, "Tracks Performed", size = TRACK_RAIL_SIZE) }
            val rails = rails(
                { rail(CatalogListKind.EVENT_PERFORMANCES, event.id, "Performances") },
                { rail(CatalogListKind.EVENT_ARTISTS, event.id, "Artists") },
                { rail(CatalogListKind.POPULAR_EVENTS, event.id, "Other Popular Events", exclude = event.id) },
            )
            _extras.value = DetailExtras(rails, tracks.await())
        }
    }

    private suspend fun loadSeriesExtras(series: EventSeriesDetail) {
        _extras.value = DetailExtras(
            rails(
                { rail(CatalogListKind.SERIES_EVENTS, series.id, "Events") },
                { rail(CatalogListKind.SERIES_PERFORMANCES, series.id, "Performances") },
            ),
        )
    }

    /**
     * A cover's context is the album it belongs to, so we pull that project: it gives us the album
     * card and every sibling cover to compare this one against.
     */
    private suspend fun loadCoverExtras(cover: CoverDetail) {
        val projectId = cover.project?.id ?: return
        val project = runCatching { catalog.detail(ContentType.PROJECTS, projectId) }.getOrNull()
        val data = (project as? CatalogDetail.Project)?.data ?: return
        val albumCard = CardData(
            contentType = ContentType.PROJECTS,
            id = data.id,
            title = data.title,
            subtitle = releaseYear(data.releaseDate).orEmpty(),
            imageUrl = data.covers.firstOrNull()?.image,
            starAverage = data.starAverage,
            reviewCount = data.reviewsCount,
            colors = data.covers.firstOrNull()?.colors(),
        )
        val siblings = data.covers.filter { it.id != cover.id }.sortedBy { it.position }.map {
            it.toCard(data.title).copy(subtitle = if (it.position == 1) "Main cover" else "Alternative cover")
        }
        _extras.value = DetailExtras(
            listOfNotNull(
                DetailRail("From the Album", listOf(albumCard)),
                siblings.takeIf { it.isNotEmpty() }?.let { DetailRail("Other Covers", it) },
            ),
        )
    }

    /** Runs several rail fetches at once and keeps the ones that came back with something. */
    private suspend fun rails(vararg loaders: suspend () -> DetailRail?): List<DetailRail> =
        coroutineScope { loaders.map { async { it() } }.mapNotNull { it.await() } }

    /**
     * Fetches one rail, dropping it entirely if it fails or comes back empty. When the server says
     * there are more than the rail shows, the rail carries the source its "see all" page needs.
     */
    private suspend fun rail(
        kind: CatalogListKind,
        id: Long,
        title: String,
        exclude: Long? = null,
        size: Int = RAIL_SIZE,
    ): DetailRail? {
        val source = CatalogListSource(kind, id, title, exclude)
        val page = runCatching { catalog.cardPage(source, limit = size) }.getOrNull() ?: return null
        if (page.cards.isEmpty()) return null
        return DetailRail(title, page.cards, seeAll = source.takeIf { page.total > page.cards.size })
    }
}
