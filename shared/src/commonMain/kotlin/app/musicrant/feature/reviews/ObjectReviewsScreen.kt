package app.musicrant.feature.reviews

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import app.musicrant.data.review.ReviewFilters
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.feature.main.PostActions
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.IconText
import app.musicrant.ui.components.PostCard
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.itemsWithAds
import app.musicrant.ui.components.rememberAdInterval

@Composable
fun ObjectReviewsScreen(
    title: String,
    contentType: String,
    viewModel: ObjectReviewsViewModel,
    actions: PostActions,
    onBack: () -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit = {},
    onShare: (String, Long) -> Unit = { _, _ -> },
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    val adInterval = rememberAdInterval()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Same top bar as the detail pages, so arriving here from one doesn't feel like a
            // different app: back arrow, centered title, nothing else.
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(AppIcons.Back, size = 24.dp, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
                IconText(
                    icon = contentIcon(contentType),
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Spacer(Modifier.size(40.dp))
            }
            Text(
                "Reviews",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            SegmentedPills(
                options = REVIEW_SORTS.map { it.replaceFirstChar { c -> c.uppercase() } },
                selectedIndex = REVIEW_SORTS.indexOf(ui.sort).coerceAtLeast(0),
                onSelect = { viewModel.setSort(REVIEW_SORTS[it]) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            ActiveFiltersRow(
                filters = ui.filters,
                contentType = contentType,
                onOpen = { showFilters = true },
                onChange = viewModel::setFilters,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
            )

            when {
                ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                ui.error != null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text(ui.error!!, color = MaterialTheme.colorScheme.error) }
                ui.items.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(
                        Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppIcon(AppIcons.Edit, size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        val filtered = ui.filters.activeCount > 0
                        Text(
                            if (filtered) "No reviews match" else "No reviews yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (filtered) "Try loosening the filters." else "Be the first to say something about it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (filtered) {
                            TextButton(onClick = { viewModel.setFilters(ReviewFilters()) }) { Text("Clear filters") }
                        }
                    }
                }
                else -> PagedColumn(
                    loadingMore = ui.loadingMore,
                    hasMore = ui.nextCursor != null,
                    onLoadMore = viewModel::loadMore,
                ) {
                    itemsWithAds(ui.items, key = { it.id }, adInterval = adInterval, placement = "reviews-$contentType-${viewModel.objectId}") { review ->
                        PostCard(
                            post = review,
                            onOpenThread = onOpenThread,
                            onLike = actions::like,
                            onRepost = actions::repost,
                            onBookmark = actions::bookmark,
                            onReport = actions::report,
                            onOpenObject = onOpenObject,
                            onOpenProfile = onOpenProfile,
                            onShare = onShare,
                        )
                    }
                }
            }
        }
    }

    if (showFilters) {
        ReviewFiltersSheet(
            initial = ui.filters,
            contentType = contentType,
            onApply = { viewModel.setFilters(it); showFilters = false },
            onDismiss = { showFilters = false },
        )
    }
}
