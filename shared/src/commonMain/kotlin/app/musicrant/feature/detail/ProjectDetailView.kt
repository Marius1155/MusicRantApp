package app.musicrant.feature.detail


import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.Colors12
import app.musicrant.data.catalog.CoverRef
import app.musicrant.data.catalog.ProjectDetail
import app.musicrant.data.catalog.ProjectSongItem
import app.musicrant.data.catalog.buckets
import app.musicrant.data.catalog.colors
import app.musicrant.feature.premium.PremiumPaywall
import app.musicrant.ui.components.TierMark
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppAccent
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.LocalIsTopScreen
import app.musicrant.ui.theme.resolve
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The album page, ported from the old iOS app's ProjectDetailView.
 *
 * Everything colorful here comes from the cover you're currently looking at: the band behind the
 * artwork, the rating bar, every track's play/rating pill and the ratings card are filled with the
 * cover's primary color, and the artist line takes its secondary. Flipping to another cover
 * cross-fades all of them at once and republishes the accent app-wide via [AppAccent].
 */
@Composable
fun ProjectDetailView(
    project: ProjectDetail,
    extras: DetailExtras,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenReviews: () -> Unit,
    onOpenSongReviews: (ProjectSongItem) -> Unit,
    onWriteReview: () -> Unit,
    onAddCover: () -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val dark = LocalIsDark.current
    val covers = remember(project.id, project.covers) { project.covers.sortedBy { it.position } }
    var coverPage by remember(project.id) { mutableStateOf(0) }
    val activeCover = covers.getOrNull(coverPage) ?: covers.firstOrNull()

    PublishAccent(activeCover?.colors(), activeCover?.id)
    val palette = animatedPalette(activeCover?.colors()?.resolve(dark) ?: neutralColors())

    // First visit to an album whose artwork hasn't been fetched yet: say so, once, rather than
    // leaving an empty frame that reads as "this album has no cover".
    var coverNotice by remember(project.id) { mutableStateOf(project.coverPending) }
    if (coverNotice) {
        AlertDialog(
            onDismissRequest = { coverNotice = false },
            title = { Text("Artwork on the way") },
            text = {
                Text(
                    "We're still fetching the cover for this release. It should appear here " +
                        "shortly - check back in a moment."
                )
            },
            confirmButton = { TextButton(onClick = { coverNotice = false }) { Text("OK") } },
        )
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = project.title,
                onBack = onBack,
                userTier = userTier,
                actions = listOfNotNull(
                    DetailMenuAction(AppIcons.Edit, "Write Review", onClick = onWriteReview),
                    if (project.canAddCover) {
                        DetailMenuAction(AppIcons.AddPhoto, "Add Cover", tier = Tiers.BASIC, onClick = onAddCover)
                    } else null,
                    onShare?.let { DetailMenuAction(AppIcons.Share, "Share", onClick = it) },
                ),
                onReport = onReport,
            )

            CoverCarousel(
                covers = covers,
                palette = palette,
                userTier = userTier,
                onCoverChange = { coverPage = it },
                onOpenCover = { id -> onOpenCard(CardData(ContentType.COVERS, id, project.title)) },
                onAddCover = onAddCover,
                canAdd = project.canAddCover,
            )

            EntityTitle(AppIcons.Disc, project.title)

            val credits = remember(project.artists) { project.artists.sortedBy { it.position } }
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
                    project.genres.firstOrNull()?.let { genreLabel(it.title) },
                    releaseYear(project.releaseDate),
                    "${project.numberOfSongs} ${trackWord(project.numberOfSongs)}",
                ),
            )

            RatingBar(project.starAverage, project.reviewsCount, palette, onOpenReviews, onWriteReview)

            Tracklist(project, palette, playingUrl, onTogglePreview, onOpenSongReviews)

            ReleaseInfo(project)

            ColoredCard(palette) {
                RatingsBlock(project.buckets(), palette)
                CategoriesBlock(project.categories, palette, userTier, ContentType.PROJECTS)
                GenreRowsBlock(project.genres, palette, onOpenGenre)
            }

            GrayTail {
                extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) }
            }
        }
    }
}

/** Publishes the entity's accent for both appearances, like the old updateAdaptiveColors() did. */
@Composable
internal fun PublishAccent(colors: Colors12?, key: Any?) {
    // Only while on top; keyed on it too, so coming back to the top re-publishes.
    val isTop = LocalIsTopScreen.current
    LaunchedEffect(key, isTop) {
        if (!isTop) return@LaunchedEffect
        val c = colors ?: return@LaunchedEffect
        AppAccent.set(light = c.resolve(false).secondary, dark = c.resolve(true).secondary)
    }
}

/**
 * The cover carousel: a colored band runs behind the middle of the artwork so the cover floats
 * over it, top and bottom hanging free. Covers ping-pong forward and back every 10 seconds, but
 * only once you've left them alone that long — swiping resets the clock, and the trailing
 * "add cover" tile is never auto-scrolled to.
 */
@Composable
private fun CoverCarousel(
    covers: List<CoverRef>,
    palette: Palette,
    userTier: String,
    onCoverChange: (Int) -> Unit,
    onOpenCover: (Long) -> Unit,
    onAddCover: () -> Unit,
    canAdd: Boolean,
) {
    val pager = rememberPagerState(pageCount = { covers.size + if (canAdd) 1 else 0 })
    var showPaywall by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }

    LaunchedEffect(pager.currentPage) {
        lastInteraction = TimeSource.Monotonic.markNow()
        if (pager.currentPage < covers.size) onCoverChange(pager.currentPage)
    }
    // Not while another screen covers this one: it stays composed there, and turning pages
    // nobody sees still lays out and loads the next cover.
    val onTop = LocalIsTopScreen.current
    LaunchedEffect(covers.size, onTop) {
        if (covers.size <= 1 || !onTop) return@LaunchedEffect
        while (true) {
            delay(500.milliseconds)
            if (lastInteraction.elapsedNow() < 10.seconds) continue
            val current = pager.currentPage
            if (current >= covers.size) continue // resting on the add tile
            if (current == covers.lastIndex) forward = false else if (current == 0) forward = true
            val next = current + if (forward) 1 else -1
            if (next in covers.indices) pager.animateScrollToPage(next)
        }
    }

    DetailHeaderBand(palette, height = { it.square }) { sizes ->
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (page < covers.size) {
                    val cover = covers[page]
                    FloatingArtwork(
                        imageUrl = cover.image,
                        width = sizes.square,
                        height = sizes.square,
                        palette = palette,
                        placeholderIcon = AppIcons.Disc,
                        // A tap opens the cover's own page (which has the fullscreen view).
                        onOpen = { onOpenCover(cover.id) },
                    )
                } else {
                    AddCoverTile(
                        size = sizes.square,
                        palette = palette,
                        onClick = {
                            if (Tiers.meets(userTier, Tiers.BASIC)) onAddCover() else showPaywall = true
                        },
                    )
                }
            }
        }
    }
    if (showPaywall) PremiumPaywall(currentTier = userTier, onDismiss = { showPaywall = false })
}

/**
 * The last page of the cover carousel: an invitation to submit artwork. One see-through rounded
 * square in the album's palette, the artwork's size and rounding, with the text and a button in
 * it. No shadow: under a see-through fill a shadow shows as a second box.
 */
@Composable
private fun AddCoverTile(size: Dp, palette: Palette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier.size(size)
            .clip(shape)
            .background(palette.box.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "Know a better cover?",
            color = palette.onBox,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "Suggest one for this album.",
            color = palette.onBoxDim,
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(palette.onBox).clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppIcon(AppIcons.Add, tint = palette.box, size = 18.dp)
            Text("Add a cover", color = palette.box, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        TierMark(Tiers.BASIC)
    }
}

@Composable
private fun Tracklist(
    project: ProjectDetail,
    palette: Palette,
    playingUrl: String?,
    onTogglePreview: (String) -> Unit,
    onOpenSongReviews: (ProjectSongItem) -> Unit,
) {
    if (project.songs.isEmpty()) return
    val albumArtists = project.artists.map { it.name }
    val multiDisc = project.songs.any { it.discNumber > 1 }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        project.songs.forEach { song ->
            if (multiDisc && song.position == 1) {
                Text(
                    "Disc ${song.discNumber}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            // Only credit a track's artists when they differ from the album's — the old app's rule.
            val songArtists = song.artists.sortedBy { it.position }.map { it.name }
            TrackRow(
                title = song.title,
                artistsLine = joinArtistNames(songArtists).takeIf { songArtists != albumArtists },
                stars = song.starAverage,
                palette = palette,
                position = song.position,
                isOut = song.isOut,
                preview = song.preview,
                playingUrl = playingUrl,
                onTogglePreview = onTogglePreview,
                onOpenSong = { onOpenSongReviews(song) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
        project.expectedTrackCount?.let { expected ->
            if (expected > project.numberOfSongs) {
                Text(
                    "${expected - project.numberOfSongs} ${trackWord(expected - project.numberOfSongs)} not yet on MusicRANT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ReleaseInfo(project: ProjectDetail) {
    val minutes = minutesCount(project.length)
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        formatReleaseDate(project.releaseDate)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "${project.numberOfSongs} ${trackWord(project.numberOfSongs)}, $minutes ${if (minutes == 1) "minute" else "minutes"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        project.recordLabel?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
