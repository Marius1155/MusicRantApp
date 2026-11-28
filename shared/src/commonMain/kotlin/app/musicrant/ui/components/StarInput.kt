package app.musicrant.ui.components

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.StarGold
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Half-star rating input (0.5–5.0). Slider-backed so the 0.5 steps are exact. */
@Composable
fun StarInput(value: Double, onValueChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppIcon(AppIcons.Star, tint = StarGold, size = 26.dp)
            Text(
                if (value <= 0.0) "Tap to rate" else label(value),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        // 10 stops: 0.5 .. 5.0 -> 9 intervals -> 8 steps between the ends.
        Slider(
            value = value.coerceIn(0.5, 5.0).toFloat(),
            onValueChange = { onValueChange(roundHalf(it.toDouble())) },
            valueRange = 0.5f..5.0f,
            steps = 8,
        )
    }
}

private fun roundHalf(v: Double): Double = (kotlin.math.round(v * 2.0) / 2.0).coerceIn(0.5, 5.0)

private fun label(v: Double): String {
    val r = (v * 10).toLong()
    return "${r / 10}.${r % 10} / 5"
}
