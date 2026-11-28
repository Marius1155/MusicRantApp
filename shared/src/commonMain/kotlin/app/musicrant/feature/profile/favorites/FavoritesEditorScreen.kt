package app.musicrant.feature.profile.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.profile.FavoriteKind
import app.musicrant.ui.components.ArtworkImage
import app.musicrant.ui.components.CompactTextField
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/**
 * Pick and rank your profile favourites. A category at a time: search to add (up to ten), and
 * the list below is the ranking, first = number one. Changes save as you make them.
 */
@Composable
fun FavoritesEditorScreen(viewModel: FavoritesEditorViewModel, onBack: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    // The view model outlives one visit; start each from what the server has.
    LaunchedEffect(Unit) { viewModel.load() }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.Back) }
            Text("Your favorites", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (ui.loading && ui.picks.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        KindChips(
            kinds = FavoriteKind.entries,
            selected = ui.kind,
            onSelect = viewModel::selectKind,
            label = { kind -> ui.picks[kind]?.size?.takeIf { it > 0 }?.let { "${kind.label} $it" } ?: kind.label },
        )
        CompactTextField(
            value = ui.query,
            onValueChange = viewModel::setQuery,
            singleLine = true,
            enabled = !ui.full || ui.query.isNotEmpty(),
            placeholder = {
                Text(if (ui.full) "You've picked all ${FavoriteKind.MAX}" else "Search ${ui.kind.noun} to add")
            },
            leadingIcon = { AppIcon(AppIcons.Search, size = 18.dp) },
            trailingIcon = if (ui.query.isNotEmpty()) {
                { AppIcon(AppIcons.Close, size = 18.dp, modifier = Modifier.clip(CircleShape).clickable { viewModel.setQuery("") }.padding(4.dp)) }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        ui.error?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().clickable(onClick = viewModel::dismissError).padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (ui.query.isNotBlank()) {
            SearchResults(ui, onAdd = viewModel::add, onRemove = viewModel::remove)
        } else {
            Ranking(ui, onMove = viewModel::move, onRemove = viewModel::remove)
        }
    }
}

@Composable
private fun SearchResults(ui: FavoritesEditorState, onAdd: (FavoritePick) -> Unit, onRemove: (Long) -> Unit) {
    when {
        ui.searching && ui.results.isEmpty() -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        ui.results.isEmpty() -> Hint("Nothing found for \"${ui.query.trim()}\".")
        else -> {
            val chosen = ui.current.map { it.objectId }.toSet()
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(ui.results, key = { _, r -> "r-${r.objectId}" }) { _, pick ->
                    val isIn = pick.objectId in chosen
                    PickRow(ui.kind, pick) {
                        when {
                            isIn -> RowAction(AppIcons.Check, MaterialTheme.colorScheme.primary) { onRemove(pick.objectId) }
                            !ui.full -> RowAction(AppIcons.Add, MaterialTheme.colorScheme.onSurface) { onAdd(pick) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ranking(ui: FavoritesEditorState, onMove: (Long, Int) -> Unit, onRemove: (Long) -> Unit) {
    val picks = ui.current
    if (picks.isEmpty()) {
        Hint("No favorite ${ui.kind.noun} yet. Search above to add up to ${FavoriteKind.MAX}. A category with nothing in it stays off your profile.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item("count") {
            Text(
                "${picks.size} of ${FavoriteKind.MAX} · the order is your ranking",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        itemsIndexed(picks, key = { _, p -> "p-${p.objectId}" }) { i, pick ->
            PickRow(ui.kind, pick, rank = i + 1, modifier = Modifier.animateItem()) {
                RowAction(AppIcons.ArrowUpward, MaterialTheme.colorScheme.onSurfaceVariant, enabled = i > 0) { onMove(pick.objectId, -1) }
                RowAction(AppIcons.ArrowDownward, MaterialTheme.colorScheme.onSurfaceVariant, enabled = i < picks.lastIndex) { onMove(pick.objectId, 1) }
                RowAction(AppIcons.Close, MaterialTheme.colorScheme.onSurfaceVariant) { onRemove(pick.objectId) }
            }
        }
    }
}

@Composable
private fun PickRow(
    kind: FavoriteKind,
    pick: FavoritePick,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    actions: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank != null) {
            Text(
                "$rank",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp),
            )
        }
        ArtworkImage(
            url = pick.image,
            icon = contentIcon(kind.contentType),
            person = kind == FavoriteKind.Artists,
            modifier = Modifier.height(48.dp).width(if (kind.wide) 85.dp else 48.dp).clip(kind.artShape(8)),
        )
        Column(Modifier.weight(1f)) {
            Text(pick.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (pick.subtitle.isNotBlank()) {
                Text(pick.subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row { actions() }
    }
}

@Composable
private fun RowAction(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, enabled: Boolean = true, onClick: () -> Unit) {
    AppIcon(
        icon, size = 20.dp, tint = if (enabled) tint else tint.copy(alpha = 0.25f),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = enabled, onClick = onClick).padding(9.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(32.dp),
    )
}
