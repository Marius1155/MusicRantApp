package app.musicrant.feature.cover

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.PhotoSourceMenu
import app.musicrant.ui.components.rememberCroppedPhotoPicker

/**
 * Add an alternative album cover: pick an image, drag to frame it (forced square), then upload.
 * Staff uploads go live immediately; everyone else's are queued for moderation.
 */
@Composable
fun AddCoverScreen(
    viewModel: AddCoverViewModel,
    projectTitle: String,
    autoApprove: Boolean,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(ui.done) { if (ui.done) onDone() }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.Back) }
            Text(
                "Add cover · $projectTitle",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        val pick = rememberCroppedPhotoPicker(CropSpec.Cover, viewModel::setCropped)
        var sourceMenu by remember { mutableStateOf(false) }
        val bytes = ui.bytes
        if (bytes == null) {
            Text("Pick an image or take a photo, then frame it as a square.")
            Box {
                Button(onClick = { sourceMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Choose image") }
                PhotoSourceMenu(expanded = sourceMenu, onDismiss = { sourceMenu = false }, onPick = pick)
            }
        } else {
            // Exactly what will be uploaded: the cropper's output.
            AsyncImage(
                model = bytes,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (!autoApprove) {
                Text(
                    "A moderator reviews it before it goes live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    OutlinedButton(onClick = { sourceMenu = true }, enabled = !ui.submitting) { Text("Replace") }
                    PhotoSourceMenu(expanded = sourceMenu, onDismiss = { sourceMenu = false }, onPick = pick)
                }
                Button(onClick = { confirm = true }, enabled = !ui.submitting, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.submitting) "Uploading…" else "Add cover")
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Add this cover?") },
            text = {
                Text(
                    if (autoApprove) "It'll be added to the album right away."
                    else "It'll be reviewed by a moderator before going live.",
                )
            },
            confirmButton = { TextButton(onClick = { confirm = false; viewModel.submit() }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
