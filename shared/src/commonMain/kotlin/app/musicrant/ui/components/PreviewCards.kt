package app.musicrant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.ContentType
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage

/**
 * The old app's carousel tile: artwork with the entity's own secondary color as a translucent
 * rating badge in the top-left corner, then an icon-prefixed title and a gray sub-line.
 *
 * [aspect] is width/height — 1f for covers, 16/9 for video thumbnails.
 */
/**
 * Rail width for [contentType] given the square side of the rail. A 16:9 card is widened rather
 * than drawn at the square width, so its artwork is exactly as tall as a cover beside it.
 */
fun railCardWidth(contentType: String, squareSide: Dp): Dp =
    if (ContentType.isWide(contentType)) squareSide * (16f / 9f) else squareSide

@Composable
fun ArtworkPreviewCard(
    card: CardData,
    icon: ImageVector,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fixed card width for rails; pass null to fill the parent (grid cells). */
    width: Dp? = 153.dp,
    aspect: Float = 1f,
    circle: Boolean = false,
) {
    val colors = card.colors?.resolve(LocalIsDark.current)
    Column(
        modifier = modifier.then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val shape: Shape = if (circle) CircleShape else RoundedCornerShape(10.dp)
        Box(Modifier.fillMaxWidth().aspectRatio(aspect), contentAlignment = Alignment.TopStart) {
            Box(
                Modifier.fillMaxSize()
                    .shadow(2.dp, shape)
                    .clip(shape)
                    // Solid gray until (or unless) there's a picture: a see-through fill let the
                    // shadow's outline show through as an odd polygon.
                    .background(placeholderGray())
                    .border(0.5.dp, Color.White.copy(alpha = 0.2f), shape),
            ) {
                ArtworkImage(card.imageUrl, icon, Modifier.fillMaxSize(), card.title)
            }
            // Artists (circles) never wore a rating badge in the old design.
            if (!circle && card.starAverage != null && card.starAverage > 0 && colors != null) {
                Row(
                    modifier = Modifier.padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.secondary.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        formatOneDecimal(card.starAverage),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSecondary,
                    )
                    AppIcon(AppIcons.Star, tint = colors.secondaryStar, size = 11.dp)
                }
            }
        }
        IconText(
            icon = icon,
            text = card.title,
            textAlign = if (circle) TextAlign.Center else null,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (circle) TextAlign.Center else null,
                modifier = Modifier.offset(y = (-2).dp).then(if (circle) Modifier.fillMaxWidth() else Modifier),
            )
        }
    }
}

private fun formatOneDecimal(value: Double): String {
    val r = (value * 10).toLong()
    return "${r / 10}.${r % 10}"
}
