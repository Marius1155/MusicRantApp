package app.musicrant.feature.messaging

import app.musicrant.ui.components.PersonPlaceholder
import app.musicrant.ui.components.UserPicture
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.core.platform.openUrl
import app.musicrant.data.catalog.colors
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.data.messaging.ParticipantOut
import app.musicrant.data.messaging.SharedLink
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.components.PhotoSourceMenu
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import app.musicrant.ui.components.rememberImageViewer
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage

/**
 * Conversation info. For a group: the photo and name in the group's own colours, members with
 * their roles, and (for admins) photo, name, invites, roles and removals. Everyone can mute,
 * see what's been shared, and leave. A DM's first tab is Options: mute, plus mute/report/block
 * the other person.
 */
@Composable
fun GroupInfoScreen(
    viewModel: GroupInfoViewModel,
    onBack: () -> Unit,
    onLeft: () -> Unit,
    onOpenProfile: (Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val isAdmin = viewModel.isAdmin
    var addingPeople by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewingMedia by remember { mutableStateOf<MessageResponse?>(null) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            if (ui.loading) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) { TextButton(onClick = onBack) { AppIcon(AppIcons.Back) } }
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            val conv = ui.conversation ?: run {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) { TextButton(onClick = onBack) { AppIcon(AppIcons.Back) } }
                Text(ui.error ?: "Not found", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                return@Column
            }

            InfoHeader(
                title = conv.title,
                subtitle = if (conv.isGroup) "Group · ${conv.participants.count { it.accepted }} members"
                           else conv.otherUser?.username?.let { "@$it" }.orEmpty(),
                picture = conv.picture ?: conv.otherUser?.profilePicture,
                colors = conv.colors().takeIf { (if (LocalIsDark.current) it.primaryDark else it.primaryLight).isNotBlank() },
                uploading = ui.uploadingPicture,
                canEdit = conv.isGroup && isAdmin,
                onBack = onBack,
                onPicture = viewModel::setPicture,
                onRemovePicture = if (conv.picture.isNullOrBlank()) null else viewModel::removePicture,
                onRename = { renaming = true },
            )

            ui.error?.let { err ->
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(err, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearError) { Text("OK") }
                }
            }

            TabRow(selectedTabIndex = ui.tab.ordinal) {
                InfoTab.entries.forEach { tab ->
                    Tab(
                        selected = ui.tab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                when (tab) {
                                    InfoTab.OVERVIEW -> if (conv.isGroup) "Members" else "Options"
                                    InfoTab.MEDIA -> "Media"
                                    InfoTab.LINKS -> "Links"
                                },
                            )
                        },
                    )
                }
            }

            when (ui.tab) {
                InfoTab.MEDIA -> SharedMediaGrid(ui.media, ui.loadingTab, onOpen = { viewingMedia = it })
                InfoTab.LINKS -> SharedLinksList(ui.links, ui.loadingTab)
                InfoTab.OVERVIEW -> LazyColumn(Modifier.fillMaxSize()) {
                    if (conv.isGroup && isAdmin) item("add") {
                        ActionRow(AppIcons.PersonAdd, "Add people", MaterialTheme.colorScheme.primary) { addingPeople = true }
                    }
                    ui.options?.let { options ->
                        item("options") {
                            val state by options.state.collectAsStateWithLifecycle()
                            state.error?.let { err ->
                                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                                     modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            }
                            ConversationOptionRows(
                                state = state,
                                otherUser = conv.otherUser.takeIf { !conv.isGroup },
                                onMute = options::mute,
                                onUnmute = options::unmute,
                                onTogglePersonMute = options::togglePersonMute,
                                onReport = options::report,
                                onBlock = { options.block(onLeft) },
                                // A group's delete sits with "Leave group" at the bottom.
                                onDelete = if (conv.isGroup) null else ({ options.delete(onLeft) }),
                            )
                        }
                    }
                    if (conv.isGroup) {
                        item("members-label") {
                            HorizontalDivider(Modifier.padding(top = 6.dp))
                            Text(
                                "Members · ${conv.participants.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                        // Admins first, then members, invitees last.
                        val ordered = conv.participants.sortedWith(
                            compareBy<ParticipantOut>({ !it.isAdmin }, { !it.accepted }, { (it.user.displayName ?: it.user.username).lowercase() }),
                        )
                        items(ordered, key = { it.user.id }) { p ->
                            MemberRow(
                                p = p,
                                isSelf = p.user.id == viewModel.selfId,
                                viewerIsAdmin = isAdmin,
                                onOpenProfile = { onOpenProfile(p.user.id) },
                                onPromote = { viewModel.promote(p.user.id) },
                                onDemote = { viewModel.demote(p.user.id) },
                                onRemove = { viewModel.removeMember(p.user.id) },
                            )
                        }
                        item("leave") {
                            HorizontalDivider(Modifier.padding(top = 8.dp))
                            ActionRow(AppIcons.Logout, "Leave group", MaterialTheme.colorScheme.error) { confirmLeave = true }
                            ActionRow(AppIcons.Delete, "Leave and delete chat", MaterialTheme.colorScheme.error) { confirmDelete = true }
                            Box(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
                        }
                    }
                }
            }
        }
    }

    val conv = ui.conversation
    if (addingPeople && conv != null) {
        AddPeopleSheet(
            exclude = conv.participants.map { it.user.id }.toSet(),
            room = MAX_GROUP_MEMBERS - conv.participants.size,
            onAdd = { ids -> viewModel.addMembers(ids) },
            onDismiss = { addingPeople = false },
        )
    }
    if (renaming && conv != null) {
        var name by remember { mutableStateOf(conv.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Group name") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { viewModel.rename(name); renaming = false }, enabled = name.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    viewingMedia?.let { start ->
        // Swipe through everything in the grid, starting at the one tapped.
        val items = ui.media.filter { !it.mediaUrl.isNullOrBlank() }
        FullscreenMediaViewer(
            items = items.map { ViewerMedia(it.mediaUrl!!, isVideo = it.type == "VIDEO", isGif = it.type == "GIF") },
            startIndex = items.indexOfFirst { it.id == start.id }.coerceAtLeast(0),
            onDismiss = { viewingMedia = null },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Leave and delete this chat?") },
            text = { Text("You'll leave the group and its history is removed for you. Everyone else keeps theirs.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; ui.options?.delete(onLeft) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave this group?") },
            text = { Text("You'll stop getting its messages. An admin can add you back.") },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; viewModel.leave(onLeft) }) {
                    Text("Leave", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}

/**
 * The top of the page, in the conversation's colours: the photo (tap to view; admins get
 * camera/library/remove), the name (admins can rename), and a subtitle.
 */
@Composable
private fun InfoHeader(
    title: String,
    subtitle: String,
    picture: String?,
    colors: app.musicrant.data.catalog.Colors12?,
    uploading: Boolean,
    canEdit: Boolean,
    onBack: () -> Unit,
    onPicture: (ByteArray) -> Unit,
    onRemovePicture: (() -> Unit)?,
    onRename: () -> Unit,
) {
    val resolved = colors?.resolve(LocalIsDark.current)
    val band = resolved?.primary ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = resolved?.onPrimary ?: MaterialTheme.colorScheme.onSurface
    val pickPhoto = rememberCroppedPhotoPicker(CropSpec.GroupPhoto, onPicture)
    val view = rememberImageViewer()
    var photoMenu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(band).statusBarsPadding().padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp)) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.Back, tint = ink) }
        }
        Box {
            Box(
                Modifier.size(104.dp).clip(CircleShape).background(ink.copy(alpha = 0.12f))
                    .border(3.dp, ink.copy(alpha = 0.25f), CircleShape)
                    .clickable {
                        if (canEdit) photoMenu = true else picture?.takeIf { it.isNotBlank() }?.let(view)
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    uploading -> CircularProgressIndicator(Modifier.size(28.dp), color = ink)
                    !picture.isNullOrBlank() -> AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else -> PersonPlaceholder(Modifier.fillMaxSize(), group = true)
                }
            }
            if (canEdit) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, band, CircleShape).clickable { photoMenu = true },
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIcons.Camera, size = 16.dp, tint = MaterialTheme.colorScheme.onPrimary) }
                PhotoSourceMenu(expanded = photoMenu, onDismiss = { photoMenu = false }, onPick = pickPhoto, onRemove = onRemovePicture)
            }
        }
        Row(
            Modifier.padding(top = 12.dp, start = 24.dp, end = 24.dp)
                .then(if (canEdit) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRename) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink,
                 maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (canEdit) AppIcon(AppIcons.Edit, size = 16.dp, tint = ink.copy(alpha = 0.7f))
        }
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp))
        }
        if (canEdit) {
            Text(
                "The group photo sets this chat's colours.",
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBubble(icon, tint)
        Text(label, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

/** A member, with their role; tapping opens what can be done with them. */
@Composable
private fun MemberRow(
    p: ParticipantOut,
    isSelf: Boolean,
    viewerIsAdmin: Boolean,
    onOpenProfile: () -> Unit,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val name = p.user.displayName?.takeIf { it.isNotBlank() } ?: p.user.username
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PickAvatar(PickUser(p.user.id, name, p.user.username, p.user.profilePicture), 44.dp)
            Column(Modifier.weight(1f)) {
                Text(name + if (isSelf) " (you)" else "", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@${p.user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (p.isAdmin) RoleChip("Admin", MaterialTheme.colorScheme.primary)
            if (!p.accepted) RoleChip("Invited", MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppMenu(expanded = menu, onDismiss = { menu = false }) {
            AppMenuItem("View profile", icon = AppIcons.Person, onClick = { menu = false; onOpenProfile() })
            if (viewerIsAdmin && p.accepted) {
                when {
                    !p.isAdmin -> AppMenuItem("Make admin", icon = AppIcons.Shield, onClick = { menu = false; onPromote() })
                    isSelf -> AppMenuItem("Step down as admin", icon = AppIcons.Shield, onClick = { menu = false; onDemote() })
                    else -> AppMenuItem("Remove as admin", icon = AppIcons.Shield, onClick = { menu = false; onDemote() })
                }
            }
            if (viewerIsAdmin && !isSelf) {
                AppMenuItem(
                    if (p.accepted) "Remove from group" else "Cancel invite",
                    icon = AppIcons.PersonOff, destructive = true,
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
}

@Composable
private fun RoleChip(label: String, color: Color) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Pick people to add; followers of yours join, the rest are invited. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPeopleSheet(exclude: Set<Long>, room: Int, onAdd: (List<Long>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf<List<PickUser>>(emptyList()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding()) {
            Text(
                "Add people",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                "People who follow you join right away; anyone else gets an invite.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            UserMultiPicker(
                selected = picked,
                onToggle = { u -> picked = if (picked.any { it.id == u.id }) picked.filterNot { it.id == u.id } else picked + u },
                exclude = exclude,
                maxSelected = room.coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Button(
                onClick = { onAdd(picked.map { it.id }); onDismiss() },
                enabled = picked.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Text(if (picked.isEmpty()) "Add" else "Add ${picked.size}", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Everything shared in the conversation, newest first, three to a row. */
@Composable
private fun SharedMediaGrid(items: List<MessageResponse>, loading: Boolean, onOpen: (MessageResponse) -> Unit) {
    if (loading) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text("Nothing shared yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(items, key = { it.id }) { m ->
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onOpen(m) },
            ) {
                // A video shows its poster; that is the only still we have for it.
                AsyncImage(
                    model = if (m.type == "VIDEO") m.posterUrl else m.mediaUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (m.type == "VIDEO") {
                    AppIcon(AppIcons.Play, tint = Color.White, modifier = Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

@Composable
private fun SharedLinksList(items: List<SharedLink>, loading: Boolean) {
    if (loading) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text("No links shared yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(items, key = { "${it.messageId}-${it.url}" }) { link ->
            Column(
                Modifier.fillMaxWidth().clickable { openUrl(link.url) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(link.url, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Text(
                    shortHost(link.url),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun shortHost(url: String): String =
    url.substringAfter("://").substringBefore('/').removePrefix("www.")
