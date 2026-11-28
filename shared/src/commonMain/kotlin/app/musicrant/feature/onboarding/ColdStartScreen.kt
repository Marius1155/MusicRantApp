package app.musicrant.feature.onboarding

import app.musicrant.ui.components.CompactTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.CardData
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.CatalogListRow
import app.musicrant.ui.components.StarInput
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/**
 * First-run rating flow, shown full-screen after signup and before the home feed (so the feed
 * isn't generated — and cached for 15 min — before it can reflect these ratings). Entirely
 * skippable. [onFinish] is called on both "skip" and after submitting.
 */
@Composable
fun ColdStartScreen(viewModel: ColdStartViewModel, onFinish: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val showResults = ui.query.isNotBlank()
    val pickedKeys = ui.picks.map { "${it.card.contentType}-${it.card.id}" }.toSet()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rate a few things", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onFinish, enabled = !ui.submitting) { Text("Skip") }
            }
            Text(
                "Pick up to 5 you've got opinions on — it helps us tune your feed. You can skip this.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            CompactTextField(
                value = ui.query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text(if (ui.atLimit) "That's 5 — remove one to add more" else "Search songs, albums, artists…") },
                enabled = !ui.atLimit,
                singleLine = true,
                leadingIcon = { AppIcon(AppIcons.Search) },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )

            Box(Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (showResults) {
                        if (ui.searching && ui.results.isEmpty()) {
                            item("searching") {
                                Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                            }
                        }
                        items(ui.results.filter { "${it.contentType}-${it.id}" !in pickedKeys }, key = { "r-${it.contentType}-${it.id}" }) { card ->
                            CatalogListRow(card = card, onClick = { viewModel.pick(card); viewModel.setQuery("") })
                        }
                    } else {
                        if (ui.picks.isEmpty()) {
                            item("empty") {
                                Text(
                                    "Nothing added yet. Search above and tap a result to rate it.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                )
                            }
                        }
                        itemsIndexed(ui.picks, key = { _, d -> "p-${d.card.contentType}-${d.card.id}" }) { index, draft ->
                            PickEditor(
                                card = draft.card,
                                stars = draft.stars,
                                title = draft.title,
                                onStars = { viewModel.setStars(index, it) },
                                onTitle = { viewModel.setTitle(index, it) },
                                onRemove = { viewModel.remove(index) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }

            ui.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            Button(
                onClick = { viewModel.submit(onFinish) },
                enabled = !ui.submitting,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
            ) {
                Text(if (ui.submitting) "Saving…" else if (ui.canSubmit) "Rate & continue" else "Continue")
            }
        }
    }
}

@Composable
private fun PickEditor(
    card: CardData,
    stars: Double,
    title: String,
    onStars: (Double) -> Unit,
    onTitle: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CatalogArtwork(card, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)))
            Column(Modifier.weight(1f)) {
                Text(card.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (card.subtitle.isNotBlank()) {
                    Text(card.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = onRemove) { AppIcon(AppIcons.Close) }
        }
        StarInput(value = stars, onValueChange = onStars)
        CompactTextField(
            value = title,
            onValueChange = onTitle,
            placeholder = { Text("Add a title (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
