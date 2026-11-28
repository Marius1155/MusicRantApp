package app.musicrant.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.CoverDetail
import app.musicrant.data.catalog.buckets
import app.musicrant.data.catalog.colors
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve

/**
 * Covers had no page of their own in the old app — tapping one dropped you straight into its
 * reviews. This is the missing middle.
 *
 * A cover has no tracklist or release notes to break the page up, so instead of the album page's
 * separate rating bar and ratings card it gets a single plaque: the score, the breakdown and the
 * categories in one colored block, headed by the artwork it belongs to. Same language, different
 * sentence.
 */
@Composable
fun CoverDetailView(
    cover: CoverDetail,
    extras: DetailExtras,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val dark = LocalIsDark.current
    PublishAccent(cover.colors(), cover.id)
    val palette = animatedPalette(cover.colors().resolve(dark))

    val album = cover.project
    val title = album?.title ?: "Cover art"
    val positionLabel = if (cover.position == 1) "Main cover" else "Alternative cover"

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = title,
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
                    imageUrl = cover.image,
                    width = sizes.square,
                    height = sizes.square,
                    palette = palette,
                    placeholderIcon = AppIcons.Image,
                )
            }

            EntityTitle(AppIcons.Image, positionLabel)

            album?.let {
                AccentLine(
                    text = it.title,
                    palette = palette,
                    icon = AppIcons.Disc,
                    onClick = { onOpenCard(CardData(ContentType.PROJECTS, it.id, it.title)) },
                )
            }

            MetaLine(
                listOfNotNull(
                    album?.artists?.takeIf { it.isNotEmpty() }?.let { joinArtistNames(it.map { a -> a.name }) },
                    releaseYear(album?.releaseDate),
                ),
            )

            RatingPlaque(cover, palette, userTier, onOpenReviews, onWriteReview)

            GrayTail { extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) } }
        }
    }

}

/**
 * Everything about how this cover is rated, in one block. It opens with the very same rating row
 * the album and video pages carry — stars, average, review count, write-review — so the two read
 * as the same component; below the hairline it continues into the breakdown the album page keeps
 * in a separate card.
 */
@Composable
private fun RatingPlaque(
    cover: CoverDetail,
    palette: Palette,
    userTier: String,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
) {
    ColoredCard(palette) {
        RatingRow(
            starAverage = cover.starAverage,
            reviewsCount = cover.reviewsCount,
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
            RatingsChart(cover.buckets(), barColor = palette.star, textColor = palette.onBox)
        }
        CategoriesBlock(cover.categories, palette, userTier, ContentType.COVERS)
    }
}
