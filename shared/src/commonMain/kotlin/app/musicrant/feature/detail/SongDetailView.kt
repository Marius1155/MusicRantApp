package app.musicrant.feature.detail


import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.withArtists
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.SongDetail
import app.musicrant.data.catalog.buckets
import app.musicrant.data.catalog.colors
import app.musicrant.data.catalog.toCard
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve

/**
 * The song page. A track has no artwork or colors of its own, so it borrows both from the release
 * it's best known from — which is exactly why it reads like the cover page rather than the album
 * page: one plaque carrying the rating, the breakdown and the categories, with the release, videos
 * and performances it turns up in on the rails below.
 */
@Composable
fun SongDetailView(
    song: SongDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val dark = LocalIsDark.current
    val colors = song.cover?.colors()
    PublishAccent(colors, song.id)
    val palette = animatedPalette(colors?.resolve(dark) ?: neutralColors())
    val credits = remember(song.artists) { song.artists.sortedBy { it.position } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = song.title,
                onBack = onBack,
                userTier = userTier,
                actions = listOfNotNull(
                    DetailMenuAction(AppIcons.Edit, "Write Review", onClick = onWriteReview),
                    onShare?.let { DetailMenuAction(AppIcons.Share, "Share", onClick = it) },
                ),
                onReport = onReport,
            )

            DetailHeaderBand(palette, height = { it.square }) { sizes ->
                FloatingArtwork(
                    imageUrl = song.cover?.image,
                    width = sizes.square,
                    height = sizes.square,
                    palette = palette,
                    placeholderIcon = AppIcons.MusicNote,
                    // The cover is the album's: a tap goes to the album's page.
                    onOpen = song.projects.firstOrNull()?.let { project ->
                        { onOpenCard(CardData(ContentType.PROJECTS, project.id, project.title)) }
                    },
                )
            }

            EntityTitle(AppIcons.MusicNote, song.title)

            if (credits.isNotEmpty()) {
                AccentLine(
                    text = joinArtistNames(credits.map { it.name }),
                    palette = palette,
                    onClick = {
                        val primary = credits.first()
                        onOpenCard(CardData(ContentType.ARTISTS, primary.id, primary.name))
                    },
                )
            }

            MetaLine(
                listOfNotNull(
                    song.genres.firstOrNull()?.let { genreLabel(it.title) },
                    releaseYear(song.releaseDate),
                    formatLength(song.length).takeIf { it.isNotBlank() },
                    "Unreleased".takeIf { !song.isOut },
                ),
            )

            PreviewButton(song, palette, playingUrl, onTogglePreview)

            AlternativeVersions(song, extras.trackRail?.seeAll, onOpenCard, onSeeAll)

            ColoredCard(palette) {
                RatingRow(
                    starAverage = song.starAverage,
                    reviewsCount = song.reviewsCount,
                    palette = palette,
                    onOpenReviews = onOpenReviews,
                    onWriteReview = onWriteReview,
                )
                CardDivider(palette)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "How people rated it",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.onBox,
                    )
                    RatingsChart(song.buckets(), barColor = palette.star, textColor = palette.onBox)
                }
                CategoriesBlock(song.categories, palette, userTier, ContentType.SONGS)
                GenreRowsBlock(song.genres, palette, onOpenGenre)
            }

            GrayTail { extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) } }
        }
    }
}

/**
 * Other recordings of the same song: live takes, edits, remixes and covers.
 *
 * These are the versions search deliberately folds away - it shows one row per MusicBrainz
 * work so a page of results isn't twelve "Vogue"s - so this is where they have to be
 * findable. Hidden entirely when the backend sends none, which is the common case: only
 * about a fifth of recordings carry a work, though far more for well-known artists.
 */
@Composable
private fun AlternativeVersions(
    song: SongDetail,
    seeAll: CatalogListSource?,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
) {
    if (song.alternativeVersions.isEmpty()) return
    // Laid out like an artist's Top Tracks: pages of four, and the header arrow (when there are
    // more than the twelve shown here) opens every version, paginated.
    val rail = remember(song.alternativeVersions, seeAll) {
        DetailRail(
            "Alternative Versions",
            song.alternativeVersions.map { it.toCard().withArtists(it.artists) },
            seeAll = seeAll,
        )
    }
    TrackListSection(rail, onOpenCard, onSeeAll)
}

/** The one thing you can actually do with a song here: hear 30 seconds of it. */
@Composable
private fun PreviewButton(
    song: SongDetail,
    palette: Palette,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
) {
    // Always shown so every song page looks the same; without a clip it's grayed out and inert.
    val clip = song.preview?.takeIf { it.isNotBlank() }
    val playing = clip != null && clip == playingUrl
    val ink = if (clip != null) palette.onBox else palette.onBox.copy(alpha = 0.4f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.box)
            .clickable(enabled = clip != null) { clip?.let(onTogglePreview) }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(if (playing) AppIcons.Pause else AppIcons.Play, tint = ink, size = 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (playing) "Pause preview" else "Play preview",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ink,
        )
    }
}
