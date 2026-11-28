package app.musicrant.feature.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.data.review.MyReviewResponse
import app.musicrant.data.review.ReviewResponse
import app.musicrant.feature.messaging.dayLabel
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/** The viewer's own review of the object on this page, and what they can do with it. */
internal data class MyReviewUi(
    val state: MyReviewResponse?,
    val onOpen: (reviewId: Long) -> Unit,
    val onDelete: (reviewId: Long) -> Unit,
)

internal val LocalMyReview = staticCompositionLocalOf<MyReviewUi?> { null }

/** Under the rating row: "Your review ★★★★☆ · Tuesday · 3 versions", tap to open it. */
@Composable
internal fun MyReviewStrip(review: ReviewResponse, versions: Int, palette: Palette, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(color = palette.onBox.copy(alpha = 0.25f))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon(AppIcons.Check, size = 16.dp, tint = palette.star)
            Text("Your review", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.onBox)
            review.stars?.let { StarRow(it, color = palette.star, size = 13.dp) }
            Text(
                buildString {
                    append(dayLabel(review.dateCreated))
                    if (versions > 1) append(" · $versions versions")
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.onBox.copy(alpha = 0.75f),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            AppIcon(AppIcons.ChevronRight, size = 16.dp, tint = palette.onBox.copy(alpha = 0.75f))
        }
    }
}

/**
 * Free and LOUD keep one review per object: writing again means deleting the current one first.
 * Shown instead of the composer when they try.
 */
@Composable
internal fun AlreadyReviewedDialog(
    review: ReviewResponse,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("You've already reviewed this") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                review.stars?.let { StarRow(it, color = MaterialTheme.colorScheme.primary, size = 18.dp) }
                Text(
                    "Delete your review to write a new one. DEAFENING members can re-review " +
                        "and keep every earlier take on their profile.",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onOpen() }) { Text("View review") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { onDismiss(); onDelete() }) {
                    Text("Delete review", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}
