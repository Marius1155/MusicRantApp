package app.musicrant.feature.detail

import app.musicrant.ui.components.ViewerAction

import app.musicrant.data.catalog.CategoryRating

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.openUrl
import app.musicrant.data.catalog.ArtistCredit
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.Colors12
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.MusicVideoDetail
import app.musicrant.data.catalog.PerformanceDetail
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.catalog.buckets
import app.musicrant.data.catalog.colors
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve

/**
 * Music videos and performances share one page in the old design: a 16:9 thumbnail floating on the
 * colored band, the artists in accent, the setlist, and the ratings card. Only the icon, the
 * accent line's source and the rails differ, so both go through [MediaDetailView].
 */
@Composable
fun MusicVideoDetailView(
    mv: MusicVideoDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenReviews: () -> Unit,
    onOpenSongReviews: (Long, String) -> Unit,
    onWriteReview: () -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    // A music video credits whoever performs the songs in it.
    val credits = mv.songs.flatMap { it.artists }.distinctBy { it.id }
    MediaDetailView(
        title = mv.title,
        icon = AppIcons.Movie,
        colors = mv.colors(),
        thumbnail = mv.thumbnail,
        credits = credits,
        meta = listOfNotNull(
            mv.songs.firstOrNull()?.topGenre?.let { genreLabel(it.title) },
            releaseYear(mv.releaseDate),
            "${mv.numberOfSongs} ${trackWord(mv.numberOfSongs)}",
        ),
        accentKey = mv.id,
        trackCount = mv.numberOfSongs,
        starAverage = mv.starAverage,
        reviewsCount = mv.reviewsCount,
        buckets = mv.buckets(),
        songs = mv.songs,
        releaseDate = mv.releaseDate,
        length = mv.length,
        youtube = mv.youtube,
        extras = extras,
        playingUrl = playingUrl,
        onTogglePreview = onTogglePreview,
        onBack = onBack,
        onOpenCard = onOpenCard,
        onSeeAll = onSeeAll,
        onOpenReviews = onOpenReviews,
        onOpenSongReviews = onOpenSongReviews,
        onWriteReview = onWriteReview,
        onShare = onShare,
        onReport = onReport,
        userTier = userTier,
        categories = mv.categories,
        contentType = ContentType.MUSIC_VIDEOS,
    )
}

@Composable
fun PerformanceDetailView(
    performance: PerformanceDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenReviews: () -> Unit,
    onOpenSongReviews: (Long, String) -> Unit,
    onWriteReview: () -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val credits = performance.performers.mapIndexed { i, a -> ArtistCredit(a.id, a.name, i) }
    MediaDetailView(
        title = performance.title,
        icon = AppIcons.Mic,
        colors = performance.colors(),
        thumbnail = performance.thumbnail,
        credits = credits,
        meta = listOfNotNull(
            performance.songs.firstOrNull()?.topGenre?.let { genreLabel(it.title) },
            releaseYear(performance.releaseDate),
            "${performance.numberOfSongs} ${trackWord(performance.numberOfSongs)}",
        ),
        accentKey = performance.id,
        trackCount = performance.numberOfSongs,
        starAverage = performance.starAverage,
        reviewsCount = performance.reviewsCount,
        buckets = performance.buckets(),
        songs = performance.songs,
        releaseDate = performance.releaseDate,
        length = performance.length,
        youtube = performance.youtube,
        eventLine = performance.event?.let { it.id to it.name },
        extras = extras,
        playingUrl = playingUrl,
        onTogglePreview = onTogglePreview,
        onBack = onBack,
        onOpenCard = onOpenCard,
        onSeeAll = onSeeAll,
        onOpenReviews = onOpenReviews,
        onOpenSongReviews = onOpenSongReviews,
        onWriteReview = onWriteReview,
        onShare = onShare,
        onReport = onReport,
        userTier = userTier,
        categories = performance.categories,
        contentType = ContentType.PERFORMANCE_VIDEOS,
    )
}

@Composable
private fun MediaDetailView(
    title: String,
    icon: ImageVector,
    colors: Colors12,
    thumbnail: String?,
    credits: List<ArtistCredit>,
    meta: List<String>,
    accentKey: Long,
    trackCount: Int,
    starAverage: Double,
    reviewsCount: Int,
    buckets: List<Int>,
    songs: List<SongSummary>,
    releaseDate: String,
    length: Int,
    youtube: String,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenReviews: () -> Unit,
    onOpenSongReviews: (Long, String) -> Unit,
    onWriteReview: () -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
    categories: List<CategoryRating>,
    contentType: String,
    eventLine: Pair<Long, String>? = null,
) {
    val dark = LocalIsDark.current
    PublishAccent(colors, accentKey)
    val palette = animatedPalette(colors.resolve(dark))
    val watchUrl = youtube.takeIf { it.isNotBlank() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = title,
                onBack = onBack,
                userTier = userTier,
                actions = listOfNotNull(
                    DetailMenuAction(AppIcons.Edit, "Write Review", onClick = onWriteReview),
                    watchUrl?.let { DetailMenuAction(AppIcons.Play, "Watch on YouTube") { openUrl(it) } },
                    onShare?.let { DetailMenuAction(AppIcons.Share, "Share", onClick = it) },
                ),
                onReport = onReport,
            )

            DetailHeaderBand(palette, height = { it.wideHeight }) { sizes ->
                FloatingArtwork(
                    imageUrl = thumbnail,
                    width = sizes.wideWidth,
                    height = sizes.wideHeight,
                    palette = palette,
                    placeholderIcon = icon,
                    viewerAction = watchUrl?.let { url -> ViewerAction("Watch on YouTube", AppIcons.Play) { openUrl(url) } },
                )
            }

            EntityTitle(icon, title)

            if (credits.isNotEmpty()) {
                AccentLine(
                    text = joinArtistNames(credits.sortedBy { it.position }.map { it.name }),
                    palette = palette,
                    onClick = {
                        val primary = credits.minByOrNull { it.position } ?: credits.first()
                        onOpenCard(CardData(ContentType.ARTISTS, primary.id, primary.name))
                    },
                )
            }
            eventLine?.let { (eventId, name) ->
                AccentLine(
                    text = name,
                    palette = palette,
                    icon = AppIcons.Calendar,
                    onClick = { onOpenCard(CardData(ContentType.EVENTS, eventId, name)) },
                )
            }

            MetaLine(meta)

            RatingBar(starAverage, reviewsCount, palette, onOpenReviews, onWriteReview)

            if (songs.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    songs.forEach { song ->
                        TrackRow(
                            title = song.title,
                            artistsLine = joinArtistNames(song.artists.sortedBy { it.position }.map { it.name }),
                            stars = song.starAverage,
                            palette = palette,
                            isOut = song.isOut,
                            preview = song.preview,
                            playingUrl = playingUrl,
                            onTogglePreview = onTogglePreview,
                            onOpenSong = { onOpenSongReviews(song.id, song.title) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    }
                }
            }

            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                formatReleaseDate(releaseDate)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val parts = listOfNotNull(
                    "$trackCount ${trackWord(trackCount)}".takeIf { trackCount > 0 },
                    formatLength(length).takeIf { it.isNotBlank() },
                )
                if (parts.isNotEmpty()) {
                    Text(
                        parts.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ColoredCard(palette) {
                RatingsBlock(buckets, palette)
                CategoriesBlock(categories, palette, userTier, contentType)
            }

            GrayTail { extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) } }
        }
    }
}
