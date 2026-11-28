package app.musicrant.ui.components

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.StarGold
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Compact "★ 4.5 · 123" rating. Shows "No ratings yet" when empty. */
@Composable
fun StarRating(
    average: Double,
    count: Int,
    modifier: Modifier = Modifier,
    starColor: Color = Color.Unspecified,
    textColor: Color = Color.Unspecified,
) {
    val resolvedText = if (textColor == Color.Unspecified) LocalContentColor.current else textColor
    // Unspecified means "not on an entity's color" — plain gold, never the app accent.
    val resolvedStar = if (starColor == Color.Unspecified) StarGold else starColor
    if (count <= 0) {
        Text(
            "No ratings yet",
            modifier = modifier,
            style = MaterialTheme.typography.labelMedium,
            color = resolvedText.copy(alpha = 0.7f),
        )
        return
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppIcon(
            AppIcons.Star,
            tint = resolvedStar,
            size = 15.dp,
        )
        Text(
            formatAverage(average),
            color = resolvedText,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
        )
        Text("· $count", color = resolvedText.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
    }
}

private fun formatAverage(value: Double): String {
    val rounded = (value * 10).toLong()
    return "${rounded / 10}.${rounded % 10}"
}
