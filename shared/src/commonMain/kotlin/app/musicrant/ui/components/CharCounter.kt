package app.musicrant.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/** Warning amber for the "getting close" state (no Material role fits). */
private val WarningAmber = Color(0xFFE6A700)

/**
 * A live "used / limit" character counter. Neutral normally, amber within 10% of the limit,
 * red once the limit is exceeded.
 */
@Composable
fun CharCounter(current: Int, limit: Int, modifier: Modifier = Modifier) {
    val over = current > limit
    val near = !over && current >= limit * 0.9f
    val color = when {
        over -> MaterialTheme.colorScheme.error
        near -> WarningAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = "$current / $limit",
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (over || near) FontWeight.SemiBold else FontWeight.Normal,
        modifier = modifier,
    )
}
