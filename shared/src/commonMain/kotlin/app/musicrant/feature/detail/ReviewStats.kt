package app.musicrant.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.musicrant.data.catalog.CategoryRating
import app.musicrant.data.review.SubReviewTopics
import app.musicrant.feature.premium.PremiumPaywall
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.components.Tiers

/**
 * The DEAFENING category averages. [textColor] / [barColor] are passed in because the project
 * page draws this inside a cover-colored card, where the theme's surface colors wouldn't read.
 */
@Composable
fun CategoryRatingsChart(
    categories: List<CategoryRating>,
    userTier: String,
    textColor: Color,
    barColor: Color,
    contentType: String? = null,
    onOpenTopic: ((String) -> Unit)? = null,
) {
    var showPaywall by remember { mutableStateOf(false) }
    val isPro = Tiers.meets(userTier, Tiers.PRO)

    if (categories.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(textColor.copy(alpha = 0.08f))
                .clickable(enabled = !isPro) { showPaywall = true }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("No detailed ratings yet.", style = MaterialTheme.typography.bodyMedium, color = textColor)
            Text(
                categoryUpsell(contentType),
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.7f),
            )
        }
    } else {
        categories.forEach { cat ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = onOpenTopic != null) { onOpenTopic?.invoke(cat.topic) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    SubReviewTopics.label(contentType, cat.topic),
                    modifier = Modifier.width(120.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                )
                Box(
                    modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp))
                        .background(textColor.copy(alpha = 0.18f)),
                ) {
                    Box(
                        modifier = Modifier.fillMaxHeight()
                            .fillMaxWidth((cat.starAverage / 5.0).toFloat().coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(5.dp)).background(barColor),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    formatStars(cat.starAverage),
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    modifier = Modifier.padding(end = 2.dp),
                )
                AppIcon(AppIcons.Star, tint = barColor, size = 12.dp)
            }
        }
        if (!isPro) {
            TextButton(onClick = { showPaywall = true }) {
                Text("Rate categories with DEAFENING", color = barColor)
            }
        }
    }

    if (showPaywall) PremiumPaywall(currentTier = userTier, onDismiss = { showPaywall = false }, startTier = Tiers.PRO)
}


/** The empty-state pitch, naming three of this type's own categories. */
private fun categoryUpsell(contentType: String?): String {
    val names = contentType?.let { SubReviewTopics.forType(it).take(3).map { t -> t.label } }.orEmpty()
    val examples = when (names.size) {
        3 -> "${names[0]}, ${names[1]} and ${names[2]}"
        else -> "Lyrics, Production and Vocals"
    }
    return "DEAFENING members rate categories like $examples. Subscribe to contribute."
}
