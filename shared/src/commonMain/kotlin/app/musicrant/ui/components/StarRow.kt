package app.musicrant.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/**
 * The five-star strip from the old app's StarView: filled stars for the whole part, a half star
 * once the remainder reaches .45, outlines for the rest.
 */
@Composable
fun StarRow(
    stars: Double,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: Dp = 16.dp,
) {
    val full = stars.toInt().coerceIn(0, 5)
    val half = stars - full >= 0.45 && full < 5
    val empty = 5 - full - if (half) 1 else 0
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(full) { AppIcon(AppIcons.Star, tint = color, size = size) }
        if (half) AppIcon(AppIcons.StarHalf, tint = color, size = size)
        repeat(empty) { AppIcon(AppIcons.StarBorder, tint = color, size = size) }
    }
}
