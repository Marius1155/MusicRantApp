package app.musicrant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/** The canned reasons; anything else goes in the note. */
private val REPORT_REASONS = listOf(
    "Wrong or missing information",
    "Duplicate entry",
    "Wrong artwork",
    "Inappropriate content",
    "Something else",
)

/**
 * Report an object (or a post). Pick a reason, optionally say more; the sheet closes as soon as
 * it's sent — moderation is asynchronous, so there's nothing to wait for.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    subject: String,
    onSubmit: (reason: String) -> Unit,
    onDismiss: () -> Unit,
    reasons: List<String> = REPORT_REASONS,
) {
    var selected by remember { mutableStateOf(reasons.first()) }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Report an issue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subject.isNotBlank()) {
                Text(
                    subject,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            reasons.forEach { reason ->
                val isSelected = reason == selected
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                        )
                        .clickable { selected = reason }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (isSelected) AppIcon(AppIcons.Check, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Anything else? (optional)") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    onSubmit(listOfNotNull(selected, note.trim().ifBlank { null }).joinToString(" — "))
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Send report", fontWeight = FontWeight.Bold)
            }
        }
    }
}
