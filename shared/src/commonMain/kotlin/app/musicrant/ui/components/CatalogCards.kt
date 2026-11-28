package app.musicrant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.ContentType
import app.musicrant.ui.theme.LocalIsDark

import app.musicrant.ui.theme.ResolvedColors
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage

private fun CardData.shape() = if (contentType == ContentType.ARTISTS) CircleShape else RoundedCornerShape(10.dp)

@Composable
private fun CardData.resolved(): ResolvedColors? {
    val dark = LocalIsDark.current
    return colors?.resolve(dark)
}

/**
 * Artwork on a gray placeholder of the same shape. The caller sizes it; videos are 16:9 and
 * everything else 1:1, so this only fixes the shape (circle for artists) and the crop.
 */
@Composable
fun CatalogArtwork(card: CardData, modifier: Modifier = Modifier) {
    // The gray with the type's symbol in the artwork's shape until (or unless) there's a picture.
    ArtworkImage(card.imageUrl, contentIcon(card.contentType), modifier.clip(card.shape()), card.title)
}

/** A list row: artwork + title/subtitle + star, with the entity's secondary accent. */
@Composable
fun CatalogListRow(card: CardData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = card.resolved()?.secondary ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row height is fixed at 56dp for every type; a 16:9 video widens instead of being
        // cropped square, exactly as the old client did (63 tall, 112 wide vs 63 square).
        CatalogArtwork(
            card,
            modifier = if (ContentType.isWide(card.contentType)) {
                Modifier.height(56.dp).aspectRatio(16f / 9f)
            } else {
                Modifier.size(56.dp)
            },
        )
        Column(modifier = Modifier.weight(1f)) {
            IconText(
                icon = contentIcon(card.contentType),
                text = card.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.reviewable && card.starAverage != null) {
                Spacer(Modifier.height(2.dp))
                // On the plain row background the star is gold; the entity's accent stays on text.
                StarRating(average = card.starAverage, count = card.reviewCount ?: 0)
            }
        }
    }
}

/** A bold featured card: the entity's primary color fills a big box with the artwork inset. */
@Composable
fun FeaturedCard(
    card: CardData,
    onClick: () -> Unit,
    message: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = card.resolved()
    val box = colors?.primary ?: MaterialTheme.colorScheme.surfaceVariant
    val onBox = colors?.onPrimary ?: MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .width(168.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(box)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CatalogArtwork(card, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
        if (!message.isNullOrBlank()) {
            Text(message, style = MaterialTheme.typography.labelSmall, color = onBox.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconText(
            icon = contentIcon(card.contentType),
            text = card.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = onBox,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            card.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = onBox.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
