package app.musicrant.feature.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.musicrant.core.platform.openUrl
import app.musicrant.data.catalog.ArtistDetail
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.colors
import app.musicrant.ui.components.IconText
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve

/**
 * The artist page: a circular portrait over the colored band, the name on a ribbon cut from the
 * same color, one compact card carrying the overall rating and what it's made of, an About block
 * that stays out of the way until you open it, then the artist's work — top tracks, albums,
 * singles & EPs, music videos, performances — each with an arrow to its full paginated list.
 */
@Composable
fun ArtistDetailView(
    artist: ArtistDetail,
    extras: DetailExtras,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenGenre: (Long, String) -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val dark = LocalIsDark.current
    PublishAccent(artist.colors(), artist.id)
    val palette = animatedPalette(artist.colors().resolve(dark))
    val links = artist.streamingLinks() + artist.socialLinks()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = artist.name,
                onBack = onBack,
                userTier = userTier,
                actions = listOfNotNull(onShare?.let { DetailMenuAction(AppIcons.Share, "Share", onClick = it) }),
                onReport = onReport,
            )

            DetailHeaderBand(palette, height = { it.square }) { sizes ->
                FloatingArtwork(
                    imageUrl = artist.picture.ifBlank { null },
                    width = sizes.square,
                    height = sizes.square,
                    palette = palette,
                    placeholderIcon = AppIcons.Person,
                    circle = true,
                )
            }

            NameRibbon(artist.name, palette)

            MetaLine(
                listOfNotNull(
                    artist.origin.ifBlank { null },
                    artist.pronouns.ifBlank { null },
                    releaseYear(artist.birthdate)?.let { "b. $it" },
                ),
            )

            AboutBlock(artist.bio, links, palette)

            extras.trackRail?.let { TrackListSection(it, onOpenCard, onSeeAll) }

            // The stats card sits right before the gray tail, so its gradient still resolves into
            // the gray field the rails live on (the same place the old app put it).
            ColoredCard(palette) {
                RatingsCardContent(artist, palette)
                GenreRowsBlock(artist.genres, palette, onOpenGenre)
            }

            GrayTail {
                extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) }
            }
        }
    }
}

/**
 * The stats card. The old app stacked a big "Overall Rating" line above a 3+2 grid, which left a
 * lot of empty box; here the headline sits beside the breakdown, and categories nobody has rated
 * yet fade back instead of shouting "0.0".
 */
@Composable
private fun RatingsCardContent(artist: ArtistDetail, palette: Palette) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Overall Rating",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.onBoxDim,
                )
                Text(
                    formatStars(artist.starAverage),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBox,
                )
            }
            StarRow(artist.starAverage, color = palette.star, size = 18.dp)
        }
        CardDivider(palette)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StatCell(AppIcons.Disc, "Projects", artist.projectsStarAverage, palette)
            StatCell(AppIcons.MusicNote, "Tracks", artist.songsStarAverage, palette)
            StatCell(AppIcons.Image, "Covers", artist.coversStarAverage, palette)
            StatCell(AppIcons.Movie, "Videos", artist.musicVideosStarAverage, palette)
            StatCell(AppIcons.Mic, "Live", artist.performancesStarAverage, palette)
        }
    }
}

@Composable
private fun RowScope.StatCell(
    icon: ImageVector,
    label: String,
    rating: Double,
    palette: Palette,
) {
    val rated = rating > 0.0
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppIcon(icon, tint = if (rated) palette.onBox else palette.onBox.copy(alpha = 0.4f), size = 17.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (rated) formatStars(rating) else "—",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (rated) palette.onBox else palette.onBox.copy(alpha = 0.4f),
            )
            if (rated) AppIcon(AppIcons.Star, tint = palette.star, size = 11.dp)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (rated) palette.onBoxDim else palette.onBox.copy(alpha = 0.35f),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Bio and links, folded into one quiet block: three lines of bio with a "More" toggle, and the
 * links as a single scrolling row of pills so a well-connected artist can't push the page down.
 */
@Composable
private fun AboutBlock(bio: String, links: List<Pair<String, String>>, palette: Palette) {
    if (bio.isBlank() && links.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (bio.isNotBlank()) {
            Text(
                bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
            )
            Text(
                if (expanded) "Less" else "More",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
                modifier = Modifier.clickable { expanded = !expanded },
            )
        }
        if (links.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(links) { (label, url) ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .clickable { openUrl(url) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** The old RibbonShape: a banner with a triangular notch bitten out of each end. */
private data class RibbonShape(val notch: Dp = 20.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { notch.toPx() }
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - t, size.height / 2f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            lineTo(t, size.height / 2f)
            close()
        }
        return Outline.Generic(path)
    }
}

private val ArtistRibbon = RibbonShape()

@Composable
private fun NameRibbon(name: String, palette: Palette) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.widthIn(min = 220.dp).padding(horizontal = 20.dp)
                .clip(ArtistRibbon)
                .background(palette.box)
                .padding(horizontal = 40.dp, vertical = 12.dp),
        ) {
            IconText(
                icon = AppIcons.Person,
                text = name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.onBox,
                textAlign = TextAlign.Center,
            )
        }
    }
}
