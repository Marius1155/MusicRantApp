package app.musicrant.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Reasons offered when reporting a person (profiles and DMs). */
val USER_REPORT_REASONS = listOf(
    "Spam or scam",
    "Harassment or bullying",
    "Hate speech",
    "Pretending to be someone else",
    "Explicit or violent content",
    "Something else",
)

/** Confirms blocking [handle]; blocking is mutual, so it says what both sides lose. */
@Composable
fun BlockUserDialog(handle: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block $handle?") },
        text = {
            Text("You won't see each other's profiles or posts, and they can't message you. Any chat with them leaves your inbox. You can unblock them in Settings.")
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text("Block", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
