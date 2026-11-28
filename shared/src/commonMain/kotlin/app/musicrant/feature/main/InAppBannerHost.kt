package app.musicrant.feature.main

import app.musicrant.ui.components.UserPicture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.musicrant.core.push.BannerTarget
import app.musicrant.core.push.InAppBanner
import app.musicrant.core.push.InAppNotifications
import app.musicrant.data.messaging.ConversationDetail
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.messaging.WsEvent
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SHOW_MS = 4_000L
private const val DUPLICATE_WINDOW_MS = 5_000L

/**
 * The in-app notification banner (Instagram-style): something that happened while you're in
 * the app slides in at the top, stays four seconds, and can be tapped to open it or swiped up
 * to dismiss. Nothing is shown for what's already on screen: a message in the conversation
 * you're reading, or activity while you're on the Activity tab.
 */
@Composable
fun InAppBannerHost(
    socket: MessagingSocket,
    messaging: MessagingRepository,
    currentUserId: Long,
    /** The conversation on screen right now, if any. */
    openConversationId: () -> Long?,
    /** True while the Activity (notifications) tab is showing. */
    onActivityTab: () -> Boolean,
    onOpen: (BannerTarget) -> Unit,
) {
    var current by remember { mutableStateOf<InAppBanner?>(null) }
    var visible by remember { mutableStateOf(false) }
    val seen = remember { mutableMapOf<String, Long>() }
    val conversations = remember { mutableMapOf<Long, ConversationDetail>() }
    val openConv by rememberUpdatedState(openConversationId)
    val onActivity by rememberUpdatedState(onActivityTab)

    fun offer(banner: InAppBanner) {
        val alreadyHere = when (val t = banner.target) {
            is BannerTarget.Conversation -> openConv() == t.id
            else -> onActivity()
        }
        if (alreadyHere) return
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if ((seen[banner.key] ?: 0L) > now - DUPLICATE_WINDOW_MS) return
        seen[banner.key] = now
        current = banner
        visible = true
    }

    LaunchedEffect(Unit) {
        launch { InAppNotifications.banners.collect { offer(it) } }
        socket.events.collect { ev ->
            when (ev) {
                is WsEvent.NewMessage -> {
                    val msg = ev.message
                    if (msg.senderId == currentUserId || msg.type == "SYSTEM" || msg.isDeleted) return@collect
                    if (openConv() == ev.conversationId) return@collect
                    val conv = conversations[ev.conversationId]
                        ?: runCatching { messaging.conversation(ev.conversationId) }.getOrNull()?.also { conversations[it.id] = it }
                    offer(messageBanner(msg, conv))
                }
                is WsEvent.Notification -> offer(
                    InAppBanner(
                        title = when (ev.kind) {
                            "post_removed" -> "Post removed"
                            "contributor_review" -> "Video limit reached"
                            "quota_warning" -> "YouTube quota running low"
                            else -> ev.actorName.ifBlank { "MusicRANT" }
                        },
                        body = ev.text,
                        picture = ev.actorPicture,
                        target = when {
                            ev.kind == "post_removed" -> BannerTarget.Activity
                            ev.kind == "contributor_review" || ev.kind == "quota_warning" -> BannerTarget.AdminContributors
                            ev.kind == "follow" && ev.actorId != null -> BannerTarget.Profile(ev.actorId)
                            ev.targetReviewId != null -> BannerTarget.Post(ev.targetReviewId)
                            else -> BannerTarget.Activity
                        },
                        key = "n:${ev.kind}:${ev.actorId}:${ev.targetReviewId}",
                    ),
                )
                else -> Unit
            }
        }
    }

    // Each new banner restarts the clock.
    LaunchedEffect(current) {
        if (current != null) {
            delay(SHOW_MS)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible && current != null,
        enter = slideInVertically(tween(260)) { -it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(220)) { -it } + fadeOut(tween(180)),
    ) {
        current?.let { banner ->
            BannerCard(
                banner = banner,
                onClick = { visible = false; onOpen(banner.target) },
                onDismiss = { visible = false },
            )
        }
    }
}

private fun messageBanner(msg: MessageResponse, conv: ConversationDetail?): InAppBanner {
    val sender = conv?.participants?.firstOrNull { it.user.id == msg.senderId }?.user
    val senderName = sender?.displayName?.takeIf { it.isNotBlank() } ?: sender?.username ?: "New message"
    val isGroup = conv?.isGroup == true
    val body = when (msg.type) {
        "IMAGE" -> "📷 Photo"
        "VIDEO" -> "🎥 Video"
        "GIF" -> "GIF"
        "SHARE" -> "Shared something with you"
        else -> msg.text.orEmpty()
    }
    return InAppBanner(
        title = if (isGroup) "$senderName · ${conv?.name ?: "Group"}" else senderName,
        body = if (msg.forwarded) "Forwarded: $body" else body,
        picture = sender?.profilePicture ?: conv?.picture,
        target = BannerTarget.Conversation(msg.conversationId),
        key = "m:${msg.id}",
    )
}

@Composable
private fun BannerCard(banner: InAppBanner, onClick: () -> Unit, onDismiss: () -> Unit) {
    var dragY by remember(banner) { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 10.dp,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
                .offset { IntOffset(0, dragY.coerceAtMost(0f).roundToInt()) }
                .pointerInput(banner) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (dragY < -40f) onDismiss() else dragY = 0f },
                        onDragCancel = { dragY = 0f },
                    ) { change, dy -> change.consume(); dragY += dy }
                }
                .clickable(onClick = onClick),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val fromSomeone = banner.target is BannerTarget.Conversation || banner.target is BannerTarget.Profile ||
                    (banner.target is BannerTarget.Post && banner.picture != null)
                if (!banner.picture.isNullOrBlank() || fromSomeone) {
                    // A person (or a group chat): their picture, or the person placeholder.
                    UserPicture(banner.picture, Modifier.size(40.dp))
                } else {
                    // A notice from the app itself (post removed, post failed…).
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(AppIcons.Notifications, size = 20.dp, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(banner.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (banner.body.isNotBlank()) {
                        Text(banner.body, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
