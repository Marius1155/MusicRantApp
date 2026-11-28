package app.musicrant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.ui.theme.textOn

/** Server subscription tier codes and the app's marketing names for them. */
object Tiers {
    const val FREE = "free"
    const val BASIC = "basic"   // LOUD
    const val PRO = "pro"       // DEAFENING

    fun rank(tier: String?): Int = when (tier) {
        PRO -> 2
        BASIC -> 1
        else -> 0
    }

    /** Whether [userTier] is enough to use a feature that needs [requiredTier]. */
    fun meets(userTier: String?, requiredTier: String): Boolean = rank(userTier) >= rank(requiredTier)

    fun label(tier: String?): String = when (tier) {
        BASIC -> "LOUD"
        PRO -> "DEAFENING"
        else -> "Free"
    }
}

/** A small pill showing which tier a gated action needs, e.g. "LOUD". */
@Composable
fun TierMark(requiredTier: String, modifier: Modifier = Modifier) {
    val fill = if (requiredTier == Tiers.PRO) MaterialTheme.colorScheme.tertiary
    else MaterialTheme.colorScheme.primary
    Text(
        Tiers.label(requiredTier),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = textOn(fill),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(fill)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}
