package app.musicrant.feature.feed

import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.review.ReviewResponse
import app.musicrant.feature.main.PostActions
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.Refreshable
import app.musicrant.ui.components.PostCard
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.itemsWithAds
import app.musicrant.ui.components.rememberAdInterval
import app.musicrant.ui.theme.Wordmark

private enum class HomeTab(val label: String) { FOR_YOU("For You"), FOLLOWING("Following") }

/** Home feed with two pages: the ranked "For You" feed and the chronological "Following" feed. */
@Composable
fun HomeFeedScreen(
    forYouViewModel: FeedViewModel,
    followingViewModel: FollowingFeedViewModel,
    actions: PostActions,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onShare: (String, Long) -> Unit,
    onCompose: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.FOR_YOU) }
    val forYou by forYouViewModel.ui.collectAsStateWithLifecycle()
    val following by followingViewModel.ui.collectAsStateWithLifecycle()

    Scaffold(
        // The parent (TabsScreen) Scaffold already reserves the system-bar insets; without this
        // the nested Scaffold reserves them again, leaving a gap above the bottom tab bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            // The compose button wears the app's live accent, like every other primary action.
            ExtendedFloatingActionButton(
                onClick = onCompose,
                text = { Text("Post", fontWeight = FontWeight.Bold) },
                icon = { AppIcon(AppIcons.Edit) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Wordmark and switch share one line: the header stays a single band of chrome
            // instead of stacking a title bar on top of a tab bar.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Wordmark()
                SegmentedPills(
                    options = HomeTab.entries.map { it.label },
                    selectedIndex = tab.ordinal,
                    onSelect = { tab = HomeTab.entries[it] },
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (tab) {
                    HomeTab.FOR_YOU -> FeedList(
                        adPlacement = "foryou",
                        items = forYou.items,
                        loading = forYou.loading,
                        loadingMore = forYou.loadingMore,
                        hasMore = forYou.nextCursor != null,
                        error = forYou.error,
                        emptyMessage = "Your feed is empty. Follow people or review something to fill it.",
                        onLoadMore = forYouViewModel::loadMore,
                        onRefresh = { forYouViewModel.load(refresh = true) },
                        refreshing = forYou.refreshing,
                        actions = actions,
                        onOpenThread = onOpenThread,
                        onOpenObject = onOpenObject,
                        onOpenProfile = onOpenProfile,
                        onShare = onShare,
                    )
                    HomeTab.FOLLOWING -> FeedList(
                        adPlacement = "following",
                        items = following.items,
                        loading = following.loading,
                        loadingMore = following.loadingMore,
                        hasMore = following.hasMore,
                        error = following.error,
                        emptyMessage = "Posts from people you follow show up here. Follow some accounts to get started.",
                        onLoadMore = followingViewModel::loadMore,
                        onRefresh = { followingViewModel.load(refresh = true) },
                        refreshing = following.refreshing,
                        actions = actions,
                        onOpenThread = onOpenThread,
                        onOpenObject = onOpenObject,
                        onOpenProfile = onOpenProfile,
                        onShare = onShare,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedList(
    adPlacement: String,
    items: List<ReviewResponse>,
    loading: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    error: String?,
    emptyMessage: String,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    actions: PostActions,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onShare: (String, Long) -> Unit,
) {
    val adInterval = rememberAdInterval()
    when {
        loading -> Centered { CircularProgressIndicator() }
        items.isEmpty() -> Centered { EmptyState(error ?: emptyMessage, onRefresh) }
        else -> Refreshable(refreshing = refreshing, onRefresh = onRefresh) { PagedColumn(loadingMore = loadingMore, hasMore = hasMore, onLoadMore = onLoadMore) {
            itemsWithAds(items, key = { it.id }, adInterval = adInterval, placement = adPlacement) { post ->
                PostCard(
                    post = post,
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
        } }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun EmptyState(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onRetry) { Text("Refresh") }
    }
}
