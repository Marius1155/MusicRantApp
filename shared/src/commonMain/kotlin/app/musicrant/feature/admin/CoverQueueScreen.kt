package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.admin.AdminCover
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

/**
 * The pending album covers. Each card shows the submission next to the artwork it would
 * replace, because "is this cover good" is only answerable against the one already there.
 */
@Composable
fun CoverQueueScreen(
    viewModel: CoverQueueViewModel,
    onBack: () -> Unit,
    onOpenProject: (Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    // The cover being replaced, while its replacement is picked and cropped.
    var replacing by remember { mutableStateOf<app.musicrant.data.admin.AdminCover?>(null) }
    val pickReplacement = rememberCroppedPhotoPicker(CropSpec.Cover) { square ->
        replacing?.let { viewModel.replace(it, square) }
        replacing = null
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader(if (ui.total > 0) "Covers (${ui.total})" else "Covers", onBack)

            (ui.message ?: ui.error)?.let { note ->
                AdminBanner(note, isError = ui.error != null, onDismiss = viewModel::clearMessages)
            }

            when {
                ui.loading -> AdminLoading()
                ui.covers.isEmpty() -> AdminEmpty("Nothing waiting for review.")
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(ui.covers, key = { it.id }) { cover ->
                        CoverReviewCard(
                            cover = cover,
                            busy = ui.working == cover.id,
                            enabled = ui.working == null,
                            onOpenProject = { onOpenProject(cover.objectId) },
                            onApprove = { viewModel.approve(cover.id) },
                            onDisapprove = { viewModel.disapprove(cover.id) },
                            onReplace = { replacing = cover; pickReplacement(false) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverReviewCard(
    cover: AdminCover,
    busy: Boolean,
    enabled: Boolean,
    onOpenProject: () -> Unit,
    onApprove: () -> Unit,
    onDisapprove: () -> Unit,
    onReplace: () -> Unit,
) {
    AdminCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClick = onOpenProject)) {
                Text(
                    cover.projectTitle ?: "Album #${cover.objectId}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                cover.projectArtist?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CoverSlot("Current", cover.currentImage, Modifier.weight(1f))
                CoverSlot("Submitted", cover.image, Modifier.weight(1f), highlight = true)
            }

            Text(
                "Submitted by ${cover.addedByUsername?.let { "@$it" } ?: "a deleted account"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (busy) {
                Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecisionButton(
                        "Approve", AppIcons.Check, MaterialTheme.colorScheme.primary,
                        Modifier.weight(1f), enabled, onApprove,
                    )
                    DecisionButton(
                        "Reject", AppIcons.Close, MaterialTheme.colorScheme.error,
                        Modifier.weight(1f), enabled, onDisapprove,
                    )
                }
                DecisionButton(
                    "Reject & use my own image", AppIcons.AddPhoto,
                    MaterialTheme.colorScheme.tertiary, Modifier.fillMaxWidth(), enabled, onReplace,
                )
            }
        }
    }
}

/** One labelled square of artwork; an empty slot when the album has no cover yet. */
@Composable
private fun CoverSlot(label: String, url: String?, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            color = if (highlight) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AppIcon(AppIcons.Image, size = 22.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DecisionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, size = 18.dp, tint = if (enabled) color else color.copy(alpha = 0.5f))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) color else color.copy(alpha = 0.5f),
        )
    }
}
