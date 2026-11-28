package app.musicrant.feature.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogDetail
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.ContentType

/**
 * Loads one catalog object and hands it to the page for its type. Every page shares the chrome in
 * DetailChrome.kt, so they all look like the same app.
 */
@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onOpenReviews: (contentType: String, id: Long, title: String) -> Unit,
    onWriteReview: (contentType: String, id: Long, title: String) -> Unit,
    userTier: String,
    onAddCover: (projectId: Long, projectTitle: String) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onReport: (contentType: String, id: Long, reason: String) -> Unit,
    onShare: ((contentType: String, id: Long) -> Unit)? = null,
    onOpenTopicReviews: (contentType: String, id: Long, title: String, topic: String) -> Unit = { _, _, _, _ -> },
    onOpenThread: (Long) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val myReview by viewModel.myReview.collectAsStateWithLifecycle()
    // Free / LOUD with a current review get the "delete it first" prompt instead of the composer.
    var alreadyReviewed by remember { mutableStateOf(false) }
    val writeReview: (String, Long, String) -> Unit = { ct, id, title ->
        val mine = myReview
        if (mine?.review != null && !mine.canReview) alreadyReviewed = true else onWriteReview(ct, id, title)
    }
    myReview?.review?.takeIf { alreadyReviewed }?.let { current ->
        AlreadyReviewedDialog(
            review = current,
            onOpen = { onOpenThread(current.id) },
            onDelete = { viewModel.deleteMyReview(current.id) },
            onDismiss = { alreadyReviewed = false },
        )
    }
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val playingUrl by viewModel.audio.playingUrl.collectAsStateWithLifecycle()
    // Stop any playing preview when this screen leaves (the VM may outlive the composition).
    DisposableEffect(Unit) { onDispose { viewModel.audio.stop() } }

    when (val s = state) {
        DetailState.Loading -> CenterFill { CircularProgressIndicator() }
        is DetailState.Error -> CenterFill { Text(s.message, color = MaterialTheme.colorScheme.error) }
        is DetailState.Loaded -> CompositionLocalProvider(
            LocalMyReview provides MyReviewUi(myReview, onOpen = onOpenThread, onDelete = viewModel::deleteMyReview),
        ) { LoadedDetail(
            detail = s.detail,
            extras = extras,
            playingUrl = playingUrl,
            onTogglePreview = viewModel.audio::toggle,
            onBack = onBack,
            onOpenCard = onOpenCard,
            onSeeAll = onSeeAll,
            onOpenGenre = onOpenGenre,
            onReport = onReport,
            onOpenReviews = onOpenReviews,
            onWriteReview = writeReview,
            userTier = userTier,
            onAddCover = onAddCover,
            onShare = onShare,
            onOpenTopicReviews = onOpenTopicReviews,
        ) }
    }
}

@Composable
private fun LoadedDetail(
    detail: CatalogDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onReport: (String, Long, String) -> Unit,
    onOpenReviews: (String, Long, String) -> Unit,
    onWriteReview: (String, Long, String) -> Unit,
    userTier: String,
    onAddCover: (Long, String) -> Unit,
    onShare: ((String, Long) -> Unit)?,
    onOpenTopicReviews: (String, Long, String, String) -> Unit,
) {
    // A row of the category chart opens this object's reviews filtered to that topic.
    val target = reviewTarget(detail)
    CompositionLocalProvider(
        LocalOpenTopicReviews provides target?.let { (ct, id, title) -> { topic: String -> onOpenTopicReviews(ct, id, title, topic) } },
    ) {
        LoadedDetailPage(
            detail, extras, playingUrl, onTogglePreview, onBack, onOpenCard, onSeeAll, onOpenGenre, onReport,
            onOpenReviews, onWriteReview, userTier, onAddCover, onShare,
        )
    }
}

/** (content type, id, title) of the reviewable object on this page; null for artists / series. */
internal fun reviewTarget(detail: CatalogDetail): Triple<String, Long, String>? = when (detail) {
    is CatalogDetail.Project -> Triple(ContentType.PROJECTS, detail.data.id, detail.data.title)
    is CatalogDetail.Song -> Triple(ContentType.SONGS, detail.data.id, detail.data.title)
    is CatalogDetail.MusicVideo -> Triple(ContentType.MUSIC_VIDEOS, detail.data.id, detail.data.title)
    is CatalogDetail.Performance -> Triple(ContentType.PERFORMANCE_VIDEOS, detail.data.id, detail.data.title)
    is CatalogDetail.Event -> Triple(ContentType.EVENTS, detail.data.id, detail.data.name)
    is CatalogDetail.Cover -> Triple(ContentType.COVERS, detail.data.id, detail.data.project?.title ?: "Cover")
    else -> null
}

/** Set by the detail screen: opens the page's reviews filtered to one category topic. */
internal val LocalOpenTopicReviews = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
private fun LoadedDetailPage(
    detail: CatalogDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onReport: (String, Long, String) -> Unit,
    onOpenReviews: (String, Long, String) -> Unit,
    onWriteReview: (String, Long, String) -> Unit,
    userTier: String,
    onAddCover: (Long, String) -> Unit,
    onShare: ((String, Long) -> Unit)?,
) {
    // Tapping a track anywhere (tracklist, setlist) opens that song's own page.
    val onOpenSong: (Long, String) -> Unit = { id, title -> onOpenCard(CardData(ContentType.SONGS, id, title)) }

    when (detail) {
        is CatalogDetail.Project -> {
            val d = detail.data
            ProjectDetailView(
                project = d,
                extras = extras,
                playingUrl = playingUrl,
                onTogglePreview = onTogglePreview,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenReviews = { onOpenReviews(ContentType.PROJECTS, d.id, d.title) },
                onOpenSongReviews = { song -> onOpenSong(song.id, song.title) },
                onWriteReview = { onWriteReview(ContentType.PROJECTS, d.id, d.title) },
                onAddCover = { onAddCover(d.id, d.title) },
                onOpenGenre = onOpenGenre,
                onShare = onShare?.let { share -> { share(ContentType.PROJECTS, d.id) } },
                onReport = { reason -> onReport(ContentType.PROJECTS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.Song -> {
            val d = detail.data
            SongDetailView(
                song = d,
                extras = extras,
                playingUrl = playingUrl,
                onTogglePreview = onTogglePreview,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenGenre = onOpenGenre,
                onOpenReviews = { onOpenReviews(ContentType.SONGS, d.id, d.title) },
                onWriteReview = { onWriteReview(ContentType.SONGS, d.id, d.title) },
                onShare = onShare?.let { share -> { share(ContentType.SONGS, d.id) } },
                onReport = { reason -> onReport(ContentType.SONGS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.MusicVideo -> {
            val d = detail.data
            MusicVideoDetailView(
                mv = d,
                extras = extras,
                playingUrl = playingUrl,
                onTogglePreview = onTogglePreview,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenReviews = { onOpenReviews(ContentType.MUSIC_VIDEOS, d.id, d.title) },
                onOpenSongReviews = onOpenSong,
                onWriteReview = { onWriteReview(ContentType.MUSIC_VIDEOS, d.id, d.title) },
                onShare = onShare?.let { share -> { share(ContentType.MUSIC_VIDEOS, d.id) } },
                onReport = { reason -> onReport(ContentType.MUSIC_VIDEOS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.Performance -> {
            val d = detail.data
            PerformanceDetailView(
                performance = d,
                extras = extras,
                playingUrl = playingUrl,
                onTogglePreview = onTogglePreview,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenReviews = { onOpenReviews(ContentType.PERFORMANCE_VIDEOS, d.id, d.title) },
                onOpenSongReviews = onOpenSong,
                onWriteReview = { onWriteReview(ContentType.PERFORMANCE_VIDEOS, d.id, d.title) },
                onShare = onShare?.let { share -> { share(ContentType.PERFORMANCE_VIDEOS, d.id) } },
                onReport = { reason -> onReport(ContentType.PERFORMANCE_VIDEOS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.Artist -> {
            val d = detail.data
            ArtistDetailView(
                artist = d,
                extras = extras,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenGenre = onOpenGenre,
                onShare = onShare?.let { share -> { share(ContentType.ARTISTS, d.id) } },
                onReport = { reason -> onReport(ContentType.ARTISTS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.Event -> {
            val d = detail.data
            EventDetailView(
                event = d,
                extras = extras,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenReviews = { onOpenReviews(ContentType.EVENTS, d.id, d.name) },
                onWriteReview = { onWriteReview(ContentType.EVENTS, d.id, d.name) },
                onShare = onShare?.let { share -> { share(ContentType.EVENTS, d.id) } },
                onReport = { reason -> onReport(ContentType.EVENTS, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.EventSeries -> {
            val d = detail.data
            EventSeriesDetailView(
                series = d,
                extras = extras,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onShare = onShare?.let { share -> { share(ContentType.EVENT_SERIES, d.id) } },
                onReport = { reason -> onReport(ContentType.EVENT_SERIES, d.id, reason) },
                userTier = userTier,
            )
        }

        is CatalogDetail.Cover -> {
            val d = detail.data
            val title = d.project?.title ?: "Cover"
            CoverDetailView(
                cover = d,
                extras = extras,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onSeeAll = onSeeAll,
                onOpenReviews = { onOpenReviews(ContentType.COVERS, d.id, title) },
                onWriteReview = { onWriteReview(ContentType.COVERS, d.id, title) },
                onShare = onShare?.let { share -> { share(ContentType.COVERS, d.id) } },
                onReport = { reason -> onReport(ContentType.COVERS, d.id, reason) },
                userTier = userTier,
            )
        }
    }
}

@Composable
private fun CenterFill(content: @Composable () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}
