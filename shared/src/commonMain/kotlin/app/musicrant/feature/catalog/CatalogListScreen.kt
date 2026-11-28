package app.musicrant.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogListSource
import app.musicrant.data.catalog.CatalogListStyle
import app.musicrant.data.catalog.ContentType
import app.musicrant.feature.detail.SongListRow
import app.musicrant.feature.detail.iconFor
import app.musicrant.ui.components.ArtworkPreviewCard
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/**
 * The full version of a rail: an adaptive grid of artwork (or plain rows for track lists) that
 * keeps loading as you scroll, matching the old app's "see all" pages.
 */
@Composable
fun CatalogListScreen(
    source: CatalogListSource,
    viewModel: CatalogListViewModel,
    onBack: () -> Unit,
    onOpenCard: (CardData) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(AppIcons.Back, size = 24.dp, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
                Text(
                    source.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                // Balances the back button so the title stays centered.
                Box(Modifier.padding(8.dp).padding(24.dp))
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.error!!, color = MaterialTheme.colorScheme.error)
                }
                state.cards.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                source.style == CatalogListStyle.ROWS ->
                    RowsList(state, viewModel::loadMore, onOpenCard)
                else -> GridList(state, viewModel::loadMore, onOpenCard)
            }
        }
    }
}

@Composable
private fun RowsList(state: CatalogListState, onLoadMore: () -> Unit, onOpenCard: (CardData) -> Unit) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        itemsIndexed(state.cards) { index, card ->
            SongListRow(card) { onOpenCard(card) }
            if (index != state.cards.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    modifier = Modifier.padding(start = 65.dp),
                )
            }
        }
        if (state.hasMore) item { LoadingFooter() }
    }
    LoadMoreWhenNearEnd(
        lastVisible = { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 },
        total = state.cards.size,
        onLoadMore = onLoadMore,
    )
}

@Composable
private fun GridList(state: CatalogListState, onLoadMore: () -> Unit, onOpenCard: (CardData) -> Unit) {
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.cards) { card ->
            ArtworkPreviewCard(
                card = card,
                icon = iconFor(card.contentType),
                subtitle = card.subtitle,
                width = null, // fills its grid column
                aspect = if (ContentType.isWide(card.contentType)) 16f / 9f else 1f,
                circle = card.contentType == ContentType.ARTISTS,
                onClick = { onOpenCard(card) },
            )
        }
        if (state.hasMore) item(span = { GridItemSpan(maxLineSpan) }) { LoadingFooter() }
    }
    LoadMoreWhenNearEnd(
        lastVisible = { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 },
        total = state.cards.size,
        onLoadMore = onLoadMore,
    )
}

/** Asks for the next page once the last few entries come into view. */
@Composable
private fun LoadMoreWhenNearEnd(lastVisible: () -> Int, total: Int, onLoadMore: () -> Unit) {
    val nearEnd by remember(total) { derivedStateOf { total > 0 && lastVisible() >= total - 5 } }
    LaunchedEffect(nearEnd, total) { if (nearEnd) onLoadMore() }
}

@Composable
private fun LoadingFooter() {
    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

