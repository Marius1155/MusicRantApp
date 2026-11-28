package app.musicrant.feature.messaging

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.UserMini
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.main.PostActions
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import app.musicrant.ui.components.BlockUserDialog
import app.musicrant.ui.components.ReportSheet
import app.musicrant.ui.components.USER_REPORT_REASONS
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/** How long to mute a conversation for; null minutes = until unmuted. */
enum class MuteChoice(val label: String, val minutes: Int?) {
    HOUR("For 1 hour", 60),
    EIGHT_HOURS("For 8 hours", 8 * 60),
    WEEK("For 1 week", 7 * 24 * 60),
    ALWAYS("Until I turn it back on", null),
}

data class ConversationOptionsState(
    val muted: Boolean = false,
    /** ISO time a timed mute ends; null while muted = indefinitely. */
    val mutedUntil: String? = null,
    /** Whether you mute the other person of a DM (their posts and notifications). */
    val personMuted: Boolean = false,
    val error: String? = null,
)

/**
 * The per-conversation actions shared by the Options tab and the inbox long-press: muting the
 * chat, and for a DM muting, reporting or blocking the other person.
 */
class ConversationOptionsController(
    private val convId: Long,
    private val otherUserId: Long?,
    muted: Boolean,
    mutedUntil: String?,
    private val scope: CoroutineScope,
    private val messaging: MessagingRepository,
    private val profiles: ProfileRepository,
    private val actions: PostActions,
) {
    private val _state = MutableStateFlow(ConversationOptionsState(muted = muted, mutedUntil = mutedUntil.takeIf { muted }))
    val state: StateFlow<ConversationOptionsState> = _state.asStateFlow()

    init {
        otherUserId?.let { id ->
            scope.launch {
                runCatching { profiles.profile(id) }.onSuccess { p -> _state.update { it.copy(personMuted = p.isMuted) } }
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    fun mute(choice: MuteChoice) {
        val before = _state.value
        val until = choice.minutes?.let { (Clock.System.now() + it.minutes).toString() }
        _state.update { it.copy(muted = true, mutedUntil = until, error = null) }
        scope.launch {
            runCatching { messaging.mute(convId, choice.minutes) }
                .onFailure { _state.value = before.copy(error = "Couldn't mute this chat.") }
        }
    }

    fun unmute() {
        val before = _state.value
        _state.update { it.copy(muted = false, mutedUntil = null, error = null) }
        scope.launch {
            runCatching { messaging.unmute(convId) }
                .onFailure { _state.value = before.copy(error = "Couldn't unmute this chat.") }
        }
    }

    fun togglePersonMute() {
        val id = otherUserId ?: return
        val mute = !_state.value.personMuted
        _state.update { it.copy(personMuted = mute, error = null) }
        scope.launch {
            runCatching { if (mute) profiles.mute(id) else profiles.unmute(id) }
                .onFailure { _state.update { it.copy(personMuted = !mute, error = "Couldn't change that.") } }
        }
    }

    fun report(reason: String) {
        otherUserId?.let { actions.reportObject("users", it, reason) }
    }

    /** Blocking hides the DM from the inbox, so [onBlocked] usually leaves the screen. */
    fun block(onBlocked: () -> Unit) {
        val id = otherUserId ?: return
        scope.launch {
            runCatching { profiles.block(id) }
                .onSuccess { onBlocked() }
                .onFailure { _state.update { it.copy(error = "Couldn't block them.") } }
        }
    }

    /** Delete for you. [onDeleted] leaves the screen; the chat is gone from the inbox. */
    fun delete(onDeleted: () -> Unit) {
        scope.launch {
            runCatching { messaging.deleteConversation(convId) }
                .onSuccess { onDeleted() }
                .onFailure { _state.update { it.copy(error = "Couldn't delete this chat.") } }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }
}

/** "Muted until 14:05" / "Muted until Thu 14:05" / "Muted until you turn it back on". */
private fun muteStatus(state: ConversationOptionsState): String = when {
    !state.muted -> "Turn off alerts for new messages."
    state.mutedUntil == null -> "Muted until you turn it back on"
    else -> {
        val day = dayLabel(state.mutedUntil)
        val time = timeOnly(state.mutedUntil)
        if (day == "Today") "Muted until $time" else "Muted until $day $time"
    }
}

/**
 * The option rows. [otherUser] (DMs only) adds mute/report/block for that person; [onLeave]
 * (groups) adds a confirmed "Leave group"; [onDelete] adds a confirmed delete-for-you.
 */
@Composable
fun ConversationOptionRows(
    state: ConversationOptionsState,
    otherUser: UserMini?,
    onMute: (MuteChoice) -> Unit,
    onUnmute: () -> Unit,
    onTogglePersonMute: () -> Unit,
    onReport: (String) -> Unit,
    onBlock: () -> Unit,
    onLeave: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    isGroup: Boolean = false,
) {
    var muteMenu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val handle = otherUser?.let { "@${it.username}" }

    Column(Modifier.fillMaxWidth()) {
        Box {
            OptionRow(
                icon = AppIcons.Notifications,
                title = "Mute notifications",
                subtitle = muteStatus(state),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { if (state.muted) onUnmute() else muteMenu = true },
                trailing = { Switch(checked = state.muted, onCheckedChange = { on -> if (on) muteMenu = true else onUnmute() }) },
            )
            AppMenu(expanded = muteMenu, onDismiss = { muteMenu = false }) {
                MuteChoice.entries.forEach { choice ->
                    AppMenuItem(choice.label, icon = AppIcons.Notifications, onClick = { muteMenu = false; onMute(choice) })
                }
            }
        }
        if (handle != null) {
            OptionRow(
                icon = AppIcons.PersonOff,
                title = if (state.personMuted) "Unmute $handle" else "Mute $handle",
                subtitle = if (state.personMuted) "Their posts and notifications are hidden from you."
                           else "Hide their posts and notifications. They won't know.",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onTogglePersonMute,
            )
            OptionRow(
                icon = AppIcons.Flag,
                title = "Report $handle",
                subtitle = null,
                tint = MaterialTheme.colorScheme.error,
                onClick = { reporting = true },
            )
            OptionRow(
                icon = AppIcons.Block,
                title = "Block $handle",
                subtitle = null,
                tint = MaterialTheme.colorScheme.error,
                onClick = { confirmBlock = true },
            )
        }
        if (onLeave != null) {
            OptionRow(
                icon = AppIcons.Logout,
                title = "Leave group",
                subtitle = null,
                tint = MaterialTheme.colorScheme.error,
                onClick = { confirmLeave = true },
            )
        }
        if (onDelete != null) {
            OptionRow(
                icon = AppIcons.Delete,
                title = if (isGroup) "Leave and delete chat" else "Delete chat",
                subtitle = null,
                tint = MaterialTheme.colorScheme.error,
                onClick = { confirmDelete = true },
            )
        }
    }

    if (reporting && handle != null) {
        ReportSheet(
            subject = handle,
            reasons = USER_REPORT_REASONS,
            onSubmit = { reason -> onReport(reason); reporting = false },
            onDismiss = { reporting = false },
        )
    }
    if (confirmBlock && handle != null) {
        BlockUserDialog(handle, onConfirm = onBlock, onDismiss = { confirmBlock = false })
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (isGroup) "Leave and delete this chat?" else "Delete this chat?") },
            text = {
                Text(
                    if (isGroup) "You'll leave the group and its history is removed for you. Everyone else keeps theirs."
                    else "The chat is deleted for you only; ${handle ?: "they"} keeps their copy. If they message you again it comes back, with just the new messages.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (confirmLeave && onLeave != null) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave this group?") },
            text = { Text("You'll stop getting its messages. An admin can add you back.") },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; onLeave() }) { Text("Leave", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun IconBubble(icon: ImageVector, tint: Color) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        AppIcon(icon, size = 20.dp, tint = tint)
    }
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    tint: Color,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBubble(icon, tint)
        Column(Modifier.weight(1f)) {
            val ink = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface
            Text(title, fontWeight = FontWeight.SemiBold, color = ink)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}
