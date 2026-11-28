package app.musicrant.feature.notifications

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.Refreshable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.notification.NotificationActor
import app.musicrant.data.notification.NotificationResponse
import app.musicrant.feature.messaging.relativeTime
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

/**
 * The activity centre. Everything that happened to you, filterable by kind, with unread rows
 * tinted and badged so you can see at a glance what's new. Opening it marks them all read, so
 * they show as read on the next visit.
 */
@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel,
    onOpenThread: (Long) -> Unit,
    onOpenProfile: (Long) -> Unit = {},
    onOpenContributors: () -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    // Every visit refreshes and marks everything read (see onEnter).
    LaunchedEffect(Unit) { viewModel.onEnter() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Activity",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            if (ui.unreadCount > 0) {
                Spacer(Modifier.size(8.dp))
                Box(
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${ui.unreadCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }

        SegmentedPills(
            options = NotificationFilter.entries.map { it.label },
            selectedIndex = ui.filter.ordinal,
            onSelect = { viewModel.setFilter(NotificationFilter.entries[it]) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )

        val visible = ui.visible
        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            visible.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                Column(
                    Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(AppIcons.Notifications, size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        ui.error ?: if (ui.filter == NotificationFilter.ALL) "Nothing yet" else "Nothing here",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Likes, replies and follows will show up here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> Refreshable(refreshing = ui.refreshing, onRefresh = viewModel::refresh) { PagedColumn(
                loadingMore = ui.loadingMore,
                hasMore = viewModel.hasMore,
                onLoadMore = viewModel::loadMore,
            ) {
                items(visible, key = { it.id }) { n -> NotificationRow(n, onOpenThread, onOpenProfile, onOpenContributors) }
            } }
        }
    }
}

@Composable
private fun NotificationRow(
    n: NotificationResponse,
    onOpenThread: (Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenContributors: () -> Unit,
) {
    val staffNotice = n.type == "contributor_review" || n.type == "quota_warning"
    val actor = n.actors.firstOrNull()
    val target = n.targetReviewId
    val kind = kindOf(n.type)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            // Unread rows carry a wash of the accent instead of just bolder text.
            .background(if (n.isRead) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            // A removed post has nothing left to open.
            .let {
                when {
                    staffNotice -> it.clickable(onClick = onOpenContributors)
                    n.type != "follow" && n.type != "post_removed" && target != null -> it.clickable { onOpenThread(target) }
                    else -> it
                }
            }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            if (n.type == "post_removed" || n.type == "quota_warning") {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIcons.Shield, size = 22.dp, tint = MaterialTheme.colorScheme.error) }
            } else {
                Avatar(actor, onClick = { actor?.let { onOpenProfile(it.id) } })
            }
            // The kind of activity, badged on the avatar — you can read the list by icon alone.
            Box(
                Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape)
                    .background(kind.second),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(kind.first, size = 11.dp, tint = Color.White)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                describe(n, actor),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                relativeTime(n.updatedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!n.isRead) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** Icon + badge color per activity type. */
@Composable
private fun kindOf(type: String): Pair<ImageVector, Color> = when (type) {
    "like" -> AppIcons.Heart to Color(0xFFE0245E)
    "reply" -> AppIcons.Comment to MaterialTheme.colorScheme.primary
    "repost" -> AppIcons.Repeat to Color(0xFF17BF63)
    "follow" -> AppIcons.Person to Color(0xFF794BC4)
    "mention" -> AppIcons.Comment to MaterialTheme.colorScheme.primary
    "post_removed" -> AppIcons.Shield to MaterialTheme.colorScheme.error
    "contributor_review" -> AppIcons.Movie to MaterialTheme.colorScheme.primary
    "quota_warning" -> AppIcons.Shield to MaterialTheme.colorScheme.error
    else -> AppIcons.Notifications to MaterialTheme.colorScheme.primary
}

@Composable
private fun Avatar(actor: NotificationActor?, onClick: () -> Unit) {
    UserPicture(actor?.profilePicture, Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentDescription = actor?.name)
}

private fun describe(n: NotificationResponse, actor: NotificationActor?) = buildAnnotatedString {
    if (n.type == "post_removed") {
        // A notice from MusicRANT itself, not someone's activity.
        withStyle(SpanBold) { append("Your post was removed") }
        append(" because its video breaks our content rules.")
        return@buildAnnotatedString
    }
    if (n.type == "quota_warning") {
        withStyle(SpanBold) { append("YouTube quota is running low") }
        append(". Adding videos pauses for everyone if it runs out today.")
        return@buildAnnotatedString
    }
    if (n.type == "contributor_review") {
        withStyle(SpanBold) { append(actor?.name ?: "Someone") }
        if (n.count > 1) append(" and ${n.count - 1} other${if (n.count - 1 > 1) "s" else ""}")
        append(" passed today's video limit and ${if (n.count > 1) "are" else "is"} waiting for your review.")
        return@buildAnnotatedString
    }
    withStyle(SpanBold) { append(actor?.name ?: "Someone") }
    if (n.count > 1) append(" and ${n.count - 1} other${if (n.count - 1 > 1) "s" else ""}")
    append(" ")
    append(
        when (n.type) {
            "like" -> "liked your post"
            "reply" -> "replied to your post"
            "repost" -> "reposted your post"
            "follow" -> "followed you"
            "mention" -> "mentioned you"
            else -> "interacted with your post"
        },
    )
}

private val SpanBold = androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)
