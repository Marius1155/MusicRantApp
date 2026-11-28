package app.musicrant.feature.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.EventDetail
import app.musicrant.data.catalog.EventSeriesDetail
import app.musicrant.data.catalog.buckets
import app.musicrant.data.catalog.colors
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve

/**
 * The event page: the event's own art (or its series' art, or its initial) over the band, the
 * series it belongs to in accent, the tracks played there, and the usual ratings card.
 */
@Composable
fun EventDetailView(
    event: EventDetail,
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
    PublishAccent(event.colors(), event.id)
    val palette = animatedPalette(event.colors().resolve(dark))
    val artwork = event.picture?.ifBlank { null } ?: event.series?.picture?.ifBlank { null }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = event.name,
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
                    imageUrl = artwork,
                    width = sizes.square,
                    height = sizes.square,
                    palette = palette,
                    placeholderIcon = AppIcons.Calendar,
                )
            }

            EntityTitle(AppIcons.Calendar, event.name)

            event.series?.let { series ->
                AccentLine(
                    text = series.name,
                    palette = palette,
                    icon = AppIcons.ListStar,
                    onClick = { onOpenCard(CardData(ContentType.EVENT_SERIES, series.id, series.name)) },
                )
            }

            MetaLine(
                listOfNotNull(
                    readableEnum(event.eventType),
                    event.location?.ifBlank { null },
                    formatReleaseDate(event.date),
                ),
            )

            RatingBar(event.starAverage, event.reviewsCount, palette, onOpenReviews, onWriteReview)

            extras.trackRail?.let { TrackListSection(it, onOpenCard, onSeeAll) }

            ColoredCard(palette) {
                RatingsBlock(event.buckets(), palette)
                CategoriesBlock(event.categories, palette, userTier, ContentType.EVENTS)
            }

            GrayTail { extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) } }
        }
    }
}

/**
 * The series page. A series isn't reviewable itself — its card leads with the overall average its
 * events earned, then the events and performances that make it up.
 */
@Composable
fun EventSeriesDetailView(
    series: EventSeriesDetail,
    extras: DetailExtras,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    onSeeAll: (CatalogListSource) -> Unit,
    onShare: (() -> Unit)?,
    onReport: (reason: String) -> Unit,
    userTier: String,
) {
    val dark = LocalIsDark.current
    PublishAccent(series.colors(), series.id)
    val palette = animatedPalette(series.colors().resolve(dark))

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            DetailTopBar(
                title = series.name,
                onBack = onBack,
                userTier = userTier,
                actions = listOfNotNull(onShare?.let { DetailMenuAction(AppIcons.Share, "Share", onClick = it) }),
                onReport = onReport,
            )

            DetailHeaderBand(palette, height = { it.square }) { sizes ->
                FloatingArtwork(
                    imageUrl = series.picture?.ifBlank { null },
                    width = sizes.square,
                    height = sizes.square,
                    palette = palette,
                    placeholderIcon = AppIcons.ListStar,
                )
            }

            EntityTitle(AppIcons.ListStar, series.name)

            MetaLine(listOfNotNull(readableEnum(series.seriesType)))

            ColoredCard(palette) {
                OverallRatingRow(series.starAverage, palette)
                if (series.description.isNotBlank()) {
                    CardDivider(palette)
                    Text(
                        series.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.onBox.copy(alpha = 0.9f),
                    )
                }
            }

            GrayTail { extras.rails.forEach { RailSection(it, onOpenCard, onSeeAll) } }
        }
    }
}
