package app.musicrant.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.core.network.ApiException
import app.musicrant.data.review.CharLimits
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.Tier
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Edit a post's text (and a review's title) inside its edit window: 5 minutes, or an hour on
 * LOUD/DEAFENING. Stars, categories, media and orderings stay as posted. The saved version is
 * published through [PostMutations] so every card showing the post updates in place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPostSheet(post: app.musicrant.data.review.ReviewResponse, tier: String, onDismiss: () -> Unit) {
    val repo: ReviewRepository = koinInject()
    val scope = rememberCoroutineScope()
    val isReview = post.kind == "review"
    var title by remember { mutableStateOf(post.title) }
    var text by remember { mutableStateOf(post.text) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val limit = if (isReview) CharLimits.review(tier) else CharLimits.post(tier)
    val changed = title != post.title || text != post.text
    // A post can be emptied only if something else (media, an ordering) still carries it.
    val carriesMore = post.media.isNotEmpty() || !post.ordering.isNullOrEmpty()
    val valid = text.length <= limit && title.length <= CharLimits.TITLE && (isReview || carriesMore || text.isNotBlank())

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (isReview) "Edit review" else "Edit post", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "You can edit for ${if (tier == Tier.FREE) "5 minutes" else "an hour"} after posting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isReview) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                minLines = 4,
                maxLines = 12,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                } ?: Text("", modifier = Modifier.weight(1f))
                CharCounter(current = text.length, limit = limit)
            }
            Button(
                onClick = {
                    saving = true
                    scope.launch {
                        runCatching { repo.edit(post, title.trim(), text.trim()) }
                            .onSuccess { PostMutations.markEdited(it); onDismiss() }
                            .onFailure { e ->
                                error = (e as? ApiException)?.message ?: "Couldn't save. Try again."
                                saving = false
                            }
                    }
                },
                enabled = changed && valid && !saving,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (saving) "Saving…" else "Save", fontWeight = FontWeight.Bold) }
        }
    }
}
