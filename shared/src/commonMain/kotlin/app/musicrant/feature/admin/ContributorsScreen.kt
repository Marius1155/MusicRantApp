package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.admin.AdminContributedVideo
import app.musicrant.data.admin.AdminContributor
import app.musicrant.feature.messaging.relativeTime
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

/**
 * People adding a lot of music videos and performances (D9). Pending: passed today's soft
 * limit and stopped at the hard one until someone here approves them. Approved: trusted
 * contributors, with a higher daily limit until it's revoked.
 */
@Composable
fun ContributorsScreen(
    viewModel: ContributorsViewModel,
    userViewModel: UserAdminViewModel,
    isSuperuser: Boolean,
    onBack: () -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val userUi by userViewModel.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, ui.items.size, ui.total) { if (nearEnd) viewModel.loadMore() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader("Contributors", onBack)

            SegmentedPills(
                options = listOf("Waiting for review", "Approved"),
                selectedIndex = ui.tab.ordinal,
                onSelect = { viewModel.setTab(ContributorTab.entries[it]) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            OutlinedTextField(
                value = ui.query,
                onValueChange = viewModel::setQuery,
                label = { Text("Username or email (start of), or id") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                leadingIcon = { AppIcon(AppIcons.Search, size = 18.dp) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            Text(
                when (ui.tab) {
                    ContributorTab.PENDING ->
                        "Passed 100 new videos today. They're paused at 200 until you approve them; approving lets them add up to 1,000 a day from now on."
                    ContributorTab.TRUSTED ->
                        "Approved contributors can add up to 1,000 new videos a day. Revoking puts them back on the normal limit."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            ui.message?.let { AdminBanner(it, isError = false, onDismiss = viewModel::clearMessages) }
            ui.error?.let { AdminBanner(it, isError = true, onDismiss = viewModel::clearMessages) }

            when {
                ui.loading && ui.items.isEmpty() -> AdminLoading()
                ui.items.isEmpty() -> AdminEmpty(
                    if (ui.tab == ContributorTab.PENDING) "Nobody is waiting for review." else "Nobody has been approved yet."
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "total") {
                        Text(
                            "${ui.total} ${if (ui.total == 1) "person" else "people"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    items(ui.items, key = { it.user.id }) { c ->
                        ContributorRow(
                            c = c,
                            tab = ui.tab,
                            busy = c.user.id in ui.working,
                            onOpenProfile = { onOpenProfile(c.user.id) },
                            onApprove = { viewModel.approve(c.user.id) },
                            onDismiss = { viewModel.dismiss(c.user.id) },
                            onRevoke = { viewModel.revoke(c.user.id) },
                            onVideos = { viewModel.openVideos(c) },
                            onMore = { userViewModel.select(c.user) },
                        )
                    }
                    if (ui.loadingMore) item(key = "more") { AdminLoading() }
                }
            }
        }
    }

    ui.videosFor?.let { who ->
        VideosSheet(
            who = who,
            videos = ui.videos,
            total = ui.videosTotal,
            loading = ui.videosLoading,
            onMore = viewModel::loadMoreVideos,
            onOpen = { v -> viewModel.closeVideos(); onOpenObject(v.contentType, v.id) },
            onDismiss = viewModel::closeVideos,
        )
    }

    // Suspend, close, comp, roles: the same sheet the Users screen uses.
    userUi.selected?.let { user ->
        UserActionSheet(
            user = user,
            history = userUi.history,
            working = userUi.working,
            message = userUi.message,
            error = userUi.error,
            isSuperuser = isSuperuser,
            onDismiss = { userViewModel.dismiss(); viewModel.load() },
            onOpenProfile = { onOpenProfile(user.id) },
            onSuspend = { duration, reason -> userViewModel.suspend(user.id, duration, reason) },
            onUnsuspend = { userViewModel.unsuspend(user.id) },
            onClose = { reason -> userViewModel.close(user.id, reason) },
            onReopen = { userViewModel.reopen(user.id) },
            onGrantComp = { tier, lifetime, expiresAt, reason ->
                userViewModel.grantComp(user.id, tier, lifetime, expiresAt, reason)
            },
            onRevokeComp = { userViewModel.revokeComp(user.id) },
            onSetRole = { role -> userViewModel.setRole(user.id, role) },
        )
    }
}

@Composable
private fun ContributorRow(
    c: AdminContributor,
    tab: ContributorTab,
    busy: Boolean,
    onOpenProfile: () -> Unit,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    onRevoke: () -> Unit,
    onVideos: () -> Unit,
    onMore: () -> Unit,
) {
    val user = c.user
    AdminCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpenProfile),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (user.profilePicture != null) {
                        AsyncImage(
                            model = user.profilePicture,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AppIcon(AppIcons.Person, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "@${user.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (user.isSuspended) StatusPill("Suspended", MaterialTheme.colorScheme.error)
                    if (user.isClosed) StatusPill("Closed", MaterialTheme.colorScheme.error)
                }
            }

            Text(
                "${c.resolvesToday} of ${c.limitToday} new lookups today · ${c.videosToday} videos added today · ${c.videosTotal} in total",
                style = MaterialTheme.typography.bodySmall,
            )
            val since = when (tab) {
                ContributorTab.PENDING -> c.flaggedAt?.let { "Passed the limit ${relativeTime(it)}" }
                ContributorTab.TRUSTED -> c.trustedAt?.let {
                    "Approved ${relativeTime(it)}" + (c.trustedByUsername?.let { by -> " by @$by" } ?: "")
                }
            }
            since?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (busy) {
                Box(Modifier.fillMaxWidth().padding(6.dp), Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        ContributorTab.PENDING -> {
                            ActionChip("Approve", AppIcons.Check, MaterialTheme.colorScheme.primary,
                                Modifier.weight(1f), true, onApprove)
                            ActionChip("Dismiss", AppIcons.Close, MaterialTheme.colorScheme.onSurfaceVariant,
                                Modifier.weight(1f), true, onDismiss)
                        }
                        ContributorTab.TRUSTED ->
                            ActionChip("Revoke approval", AppIcons.Block, MaterialTheme.colorScheme.error,
                                Modifier.weight(1f), true, onRevoke)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip("Their videos", AppIcons.Movie, MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.weight(1f), true, onVideos)
                    ActionChip("More actions", AppIcons.MoreHoriz, MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.weight(1f), true, onMore)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideosSheet(
    who: AdminContributor,
    videos: List<AdminContributedVideo>,
    total: Int,
    loading: Boolean,
    onMore: () -> Unit,
    onOpen: (AdminContributedVideo) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        val listState = rememberLazyListState()
        val nearEnd by remember {
            derivedStateOf {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= listState.layoutInfo.totalItemsCount - 4
            }
        }
        LaunchedEffect(nearEnd, videos.size, total) { if (nearEnd) onMore() }

        Text(
            "Added by @${who.user.username} · $total",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        if (videos.isEmpty() && !loading) {
            AdminEmpty("Nothing added yet.")
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(videos, key = { "${it.contentType}-${it.id}" }) { v ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(v) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AsyncImage(
                        model = v.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(v.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (v.contentType == "performance_videos") "Performance" else "Music video") +
                                (v.createdAt?.let { " · ${relativeTime(it)}" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (loading) item(key = "loading") { AdminLoading() }
        }
    }
}
