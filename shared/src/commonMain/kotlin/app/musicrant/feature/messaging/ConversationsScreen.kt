package app.musicrant.feature.messaging

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.Refreshable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.musicrant.data.messaging.MessageResponse
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.colors
import app.musicrant.data.messaging.ConversationSummary
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage

@Composable
fun ConversationsScreen(
    viewModel: ConversationsViewModel,
    currentUserId: Long,
    onOpenConversation: (Long) -> Unit,
    onNewMessage: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Messages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onNewMessage) { Text("New") }
        }
        if (ui.requests.isNotEmpty()) {
            SecondaryTabRow(selectedTabIndex = if (ui.showRequests) 1 else 0) {
                Tab(selected = !ui.showRequests, onClick = { viewModel.showRequests(false) }, text = { Text("Chats") })
                Tab(selected = ui.showRequests, onClick = { viewModel.showRequests(true) }, text = { Text("Requests (${ui.requests.size})") })
            }
        }

        val list = if (ui.showRequests) ui.requests else ui.chats
        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(
                    ui.error ?: if (ui.showRequests) "No message requests." else "No conversations yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> Refreshable(refreshing = ui.refreshing, onRefresh = viewModel::pullRefresh) { LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { conv ->
                    ConversationRow(
                        conv = conv,
                        currentUserId = currentUserId,
                        isRequest = ui.showRequests,
                        onClick = { onOpenConversation(conv.id) },
                        onLongClick = if (ui.showRequests) null else ({ viewModel.openPreview(conv) }),
                        onAccept = { viewModel.accept(conv.id) },
                        onDecline = { viewModel.decline(conv.id) },
                    )
                }
            } }
        }
    }

    ui.preview?.let { preview ->
        ConversationPreview(
            preview = preview,
            currentUserId = currentUserId,
            onOpen = { viewModel.closePreview(); onOpenConversation(preview.conv.id) },
            onDismiss = viewModel::closePreview,
            onLeave = { viewModel.leaveGroup(preview.conv.id) },
            onDelete = { viewModel.deleteConversation(preview) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conv: ConversationSummary,
    currentUserId: Long,
    isRequest: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { open -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); open() } },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConversationAvatar(conv, 52.dp)
        // Unread: the name and what was sent stand out in bold, full-strength ink.
        // Read: regular weight, the preview in the quieter colour.
        val unread = !isRequest && conv.unreadCount > 0
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conv.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (conv.isGroup) Text(" · ${conv.memberCount ?: 0}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val preview = buildString {
                if (conv.latestMessageSenderId == currentUserId) append("You: ")
                append(conv.latestMessageText.ifBlank { "No messages yet" })
            }
            Text(
                preview,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (isRequest) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onAccept) { Text("Accept") }
                OutlinedButton(onClick = onDecline) { Text("Delete") }
            }
        } else {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    relativeTime(conv.lastActivityAt ?: conv.latestMessageTime),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unread) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                        Text("${conv.unreadCount}")
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationAvatar(conv: ConversationSummary, diameter: androidx.compose.ui.unit.Dp) {
    UserPicture(
        conv.picture ?: conv.otherUser?.profilePicture,
        Modifier.size(diameter),
        contentDescription = conv.title,
        group = conv.isGroup,
    )
}

/**
 * The long-press peek (like iOS): the chat's latest messages over a dimmed inbox, and the
 * chat's options below. Reading here sends no receipt; tapping the messages opens the chat.
 */
@Composable
private fun ConversationPreview(
    preview: InboxPreview,
    currentUserId: Long,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
) {
    val conv = preview.conv
    val state by preview.options.state.collectAsStateWithLifecycle()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ConversationAvatar(conv, 36.dp)
                            Text(conv.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 380.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                        ) {
                            val messages = preview.messages
                            when {
                                messages == null -> Box(Modifier.fillMaxWidth().heightIn(min = 100.dp), Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp))
                                }
                                messages.isEmpty() -> Text("No messages yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else -> messages.forEach { PreviewBubble(it, isMine = it.senderId == currentUserId) }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    // Taps inside the options must not fall through to the dismiss scrim.
                    modifier = Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        state.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                                 modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                        ConversationOptionRows(
                            state = state,
                            otherUser = conv.otherUser.takeIf { !conv.isGroup },
                            onMute = preview.options::mute,
                            onUnmute = preview.options::unmute,
                            onTogglePersonMute = preview.options::togglePersonMute,
                            onReport = preview.options::report,
                            onBlock = { preview.options.block(onDismiss) },
                            onLeave = if (conv.isGroup) onLeave else null,
                            onDelete = onDelete,
                            isGroup = conv.isGroup,
                        )
                    }
                }
            }
        }
    }
}

/** A compact, read-only bubble for the preview. */
@Composable
private fun PreviewBubble(msg: MessageResponse, isMine: Boolean) {
    val bg = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start) {
        Box(Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp)).background(if (msg.isDeleted) Color.Transparent else bg)) {
            val still = when (msg.type) {
                "IMAGE", "GIF" -> msg.mediaUrl
                "VIDEO" -> msg.posterUrl
                else -> null
            }
            when {
                msg.isDeleted -> Text(
                    "Message deleted", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
                // View-once media has no URL here; it stays a label.
                !still.isNullOrBlank() -> AsyncImage(
                    model = still, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 140.dp, height = 110.dp),
                )
                else -> Text(
                    msg.text?.takeIf { it.isNotBlank() } ?: when (msg.type) {
                        "IMAGE" -> "Photo"
                        "VIDEO" -> "Video"
                        "GIF" -> "GIF"
                        "SHARE" -> "Shared item"
                        else -> "Message"
                    },
                    color = fg, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}
