package app.musicrant.feature.messaging

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.CompactTextField
import app.musicrant.ui.components.VideoEditorDialog
import app.musicrant.ui.components.rememberCameraCapture
import app.musicrant.ui.components.localVideoPath
import app.musicrant.ui.components.mediaPlaceholder
import app.musicrant.data.giphy.giphyIdFromUrl
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.musicrant.ui.components.VideoPlayer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.colors
import app.musicrant.data.messaging.ConversationDetail
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.data.review.ReviewResponse
import app.musicrant.feature.main.PostActions
import app.musicrant.ui.components.PostCard
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.components.GifImage
import app.musicrant.ui.components.rememberRecropper
import app.musicrant.core.media.MediaSaver
import app.musicrant.core.platform.cameraAvailable
import app.musicrant.ui.components.ImageCropperDialog
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import app.musicrant.core.platform.PlatformBackHandler
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.IconText
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextOverflow
import app.musicrant.ui.components.contentTypeLabel
import app.musicrant.ui.theme.resolve
import androidx.compose.foundation.BorderStroke
import app.musicrant.ui.components.ZoomableImage
import app.musicrant.data.catalog.Colors12
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import coil3.compose.AsyncImage
import org.koin.compose.koinInject
import app.musicrant.data.messaging.QuickReactionsStore

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    /** The sender's own profile-picture palette, used to colour their bubbles. */
    myColors: Colors12? = null,
    onBack: () -> Unit,
    onOpenGroupInfo: (Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    actions: PostActions,
    onOpenObject: (String, Long) -> Unit,
    onOpenThread: (Long) -> Unit,
    onShare: (String, Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val dark = LocalIsDark.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    var editing by remember { mutableStateOf<MessageResponse?>(null) }
    var viewingMedia by remember { mutableStateOf<MessageResponse?>(null) }
    val quickStore: QuickReactionsStore = koinInject()
    val quickReactions by quickStore.emojis.collectAsStateWithLifecycle()
    var editingReactions by remember { mutableStateOf(false) }
    var reactingWithAny by remember { mutableStateOf<Long?>(null) }
    val saver: MediaSaver = koinInject()
    var notice by remember { mutableStateOf<String?>(null) }
    // By id, so the sheet follows live reaction changes on that message.
    var reactorsFor by remember { mutableStateOf<Long?>(null) }
    var savingGif by remember { mutableStateOf<MessageResponse?>(null) }
    val showScrollDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }
    // Swipe-left on the conversation background slides every row left, revealing each message's
    // time pinned to the right edge. Negative = revealed.
    val revealPx = remember { Animatable(0f) }
    val maxRevealPx = with(density) { 64.dp.toPx() }

    val nearOldest by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= ui.messages.size - 3
        }
    }
    LaunchedEffect(nearOldest, ui.olderCursor) { if (nearOldest && ui.olderCursor != null) viewModel.loadOlder() }

    // Auto-scroll to the newest message when it arrives, but only if the user is already at the
    // bottom (index 0 in this reverse-laid-out list; <=1 tolerates the one-item shift a prepend
    // causes). If they've scrolled up reading history, leave their position alone.
    val atBottom by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
    LaunchedEffect(ui.messages.firstOrNull()?.id) {
        if (ui.messages.isNotEmpty() && atBottom) listState.animateScrollToItem(0)
    }

    // Returning to the foreground: the socket was closed in the background, so pull anything that
    // arrived meanwhile (the messages the push was about). ON_RESUME also fires on first open,
    // which is a harmless silent re-fetch right after the initial load.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    // Back leaves selection before it leaves the chat.
    PlatformBackHandler(enabled = ui.selecting) { viewModel.cancelSelection() }

    // Worked out once per change to the messages, not on every recomposition: this screen
    // recomposes on each typed character, and each row's shape parses timestamps.
    // Each message travels WITH its shape: the LazyColumn re-runs its content as soon as `ui`
    // changes, before this composition recomputes anything, so indexing a separately
    // remembered list by position read N+1 messages against N shapes and crashed on every
    // new message.
    val rows = remember(ui.messages) { ui.messages.zip(rowShapes(ui.messages)) }
    val latestMineId = remember(ui.messages) {
        ui.messages.firstOrNull { it.senderId == viewModel.currentUserId && it.type != "SYSTEM" }?.id
    }
    Column(Modifier.fillMaxSize()) {
        val conv = ui.conversation
        // Header (in selection mode: the count and a way out)
        if (ui.selecting) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = viewModel::cancelSelection) { AppIcon(AppIcons.Close) }
                Text(
                    "${ui.selectedIds.size} selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
        } else Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.ChevronLeft) }
            if (conv != null) {
                val headerPalette = (if (dark) conv.primaryDark else conv.primaryLight).isNotBlank()
                val headerColors = if (headerPalette) conv.colors().resolve(dark) else null
                val avatarBg = headerColors?.primary ?: MaterialTheme.colorScheme.surfaceVariant
                val avatarFg = headerColors?.onPrimary ?: MaterialTheme.colorScheme.onSurfaceVariant
                // Tapping a DM's header opens the other user's profile; a group's opens group info.
                Row(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable {
                        conv.otherUser?.let { onOpenProfile(it.id) } ?: onOpenGroupInfo(conv.id)
                    }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserPicture(conv.picture ?: conv.otherUser?.profilePicture, Modifier.size(34.dp), group = conv.isGroup)
                    Text(conv.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 10.dp))
                }
                // Both kinds get here: a DM has no members to manage but still has its
                // shared media, links and notification setting.
                conv?.let { TextButton(onClick = { onOpenGroupInfo(it.id) }) { Text("Info") } }
            } else {
                Text("Conversation", modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider()

        // Pending request banner (a request the viewer received)
        if (conv != null && !conv.accepted) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (conv.isGroup) "You've been invited to join ${conv.title}. Join to see and send messages."
                    else "${conv.title} wants to send you a message.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.accept() }) { Text(if (conv.isGroup) "Join" else "Accept") }
                    OutlinedButton(onClick = { viewModel.decline(); onBack() }) { Text(if (conv.isGroup) "Decline" else "Delete") }
                }
                HorizontalDivider()
            }
        }

        Box(
            Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { scope.launch { revealPx.animateTo(0f) } },
                    onDragCancel = { scope.launch { revealPx.animateTo(0f) } },
                ) { _, dragAmount ->
                    val next = (revealPx.value + dragAmount).coerceIn(-maxRevealPx, 0f)
                    scope.launch { revealPx.snapTo(next) }
                }
            },
        ) {
            when {
                ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = true,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                ) {
                    rows.forEach { (msg, shape) ->
                        val startsRun = shape.startsRun
                        val endsRun = shape.endsRun

                        if (msg.type == "SYSTEM") {
                            item(key = msg.id) { SystemLine(msg.system?.text(viewModel.currentUserId) ?: msg.text.orEmpty()) }
                        } else item(key = msg.id) {
                          SelectableRow(
                            selecting = ui.selecting,
                            selected = msg.id in ui.selectedIds,
                            selectable = msg.id > 0 && !msg.isDeleted,
                            onToggle = { viewModel.toggleSelected(msg.id) },
                          ) {
                            MessageRow(
                                msg = msg,
                                startsRun = startsRun,
                                endsRun = endsRun,
                                myColors = myColors,
                                conv = conv,
                                isMine = msg.senderId == viewModel.currentUserId,
                                receipt = viewModel.receiptFor(msg),
                                isLatestMine = latestMineId == msg.id,
                                senderName = { uid -> conv?.participants?.firstOrNull { it.user.id == uid }?.user?.let { it.displayName ?: it.username } },
                                reveal = revealPx.value,
                                onReact = { emoji -> viewModel.toggleReaction(msg.id, emoji) },
                                quickReactions = quickReactions,
                                myReaction = msg.reactions.firstOrNull { it.userId == viewModel.currentUserId }?.emoji,
                                onEditReactions = { editingReactions = true },
                                onReactWithAny = { reactingWithAny = msg.id },
                                onShowReactors = { reactorsFor = msg.id },
                                onRetry = { msg.clientMsgId?.let(viewModel::retry) },
                                viewerId = viewModel.currentUserId,
                                onOpenViewLimited = { viewModel.openViewLimited(msg) },
                                onSave = msg.mediaUrl?.takeIf {
                                    it.isNotBlank() && msg.viewLimit == null && msg.type in setOf("IMAGE", "VIDEO")
                                }?.let { url ->
                                    {
                                        scope.launch {
                                            notice = saver.save(url, isVideo = msg.type == "VIDEO")
                                                ?: if (msg.type == "VIDEO") "Saved to your videos" else "Saved to your photos"
                                        }
                                    }
                                },
                                onSaveGif = if (msg.type == "GIF" && !msg.mediaUrl.isNullOrBlank() && giphyIdFromUrl(msg.mediaUrl) != null) {
                                    { savingGif = msg }
                                } else null,
                                onReply = { viewModel.setReplyingTo(msg) },
                                onForward = { viewModel.startForward(msg.id) },
                                onDelete = { viewModel.deleteMessage(msg.id) },
                                onCopy = { msg.text?.let { clipboard.setText(AnnotatedString(it)) } },
                                onEdit = if (msg.senderId == viewModel.currentUserId && msg.type == "TEXT" &&
                                    !msg.isDeleted && !msg.text.isNullOrBlank() && msg.id > 0 && withinEditWindow(msg.time)) {
                                    { editing = msg }
                                } else null,
                                onOpenMedia = { viewingMedia = msg },
                                sharedPost = msg.shared?.review?.id?.let { ui.sharedPosts[it] },
                                actions = actions,
                                onOpenObject = onOpenObject,
                                onOpenThread = onOpenThread,
                                onShare = onShare,
                                onOpenProfile = onOpenProfile,
                            )
                          }
                        }
                        // Declared after the message so, in this reverse layout, it sits ABOVE
                        // it. One rule covers both cases: a new day starts here, or this is the
                        // oldest message and the conversation needs a date to open on.
                        if (shape.newDay) {
                            item(key = "day-${msg.id}") { DaySeparator(msg.time) }
                        }
                    }
                    if (ui.loadingOlder) {
                        item { Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) { CircularProgressIndicator() } }
                    }
                }
            }
            notice?.let { text ->
                LaunchedEffect(text) { kotlinx.coroutines.delay(2_000); notice = null }
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                        .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            if (showScrollDown) {
                Surface(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shadowElevation = 3.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AppIcon(AppIcons.ArrowDown, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Typing indicator
        val typingNames = ui.typingUserIds.mapNotNull { uid ->
            conv?.participants?.firstOrNull { it.user.id == uid }?.user?.let { it.displayName ?: it.username }
        }
        if (typingNames.isNotEmpty()) {
            Text(
                if (typingNames.size == 1) "${typingNames[0]} is typing…" else "${typingNames.size} people are typing…",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        // Reply context chip
        ui.replyingTo?.let { r ->
            Column {
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Replying to: ${r.text ?: previewLabel(r.type)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = { viewModel.setReplyingTo(null) }) { AppIcon(AppIcons.Close) }
                }
            }
        }

        // Surface send/upload failures instead of silently swallowing them.
        ui.error?.let { err ->
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(err, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { viewModel.clearError() }) { Text("Dismiss") }
            }
        }

        // Selection mode: one action, sending everything ticked on.
        if (ui.selecting) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                HorizontalDivider()
                Button(
                    onClick = viewModel::openForwardSheet,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    AppIcon(AppIcons.Forward, size = 18.dp)
                    Text(
                        if (ui.selectedIds.size == 1) "Forward" else "Forward ${ui.selectedIds.size} messages",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        } else
        // Input bar
        // A pending request or group invite has to be accepted first.
        if (conv == null || conv.accepted) {
            var attachMenu by remember { mutableStateOf(false) }
            var showGif by remember { mutableStateOf(false) }
            // Camera shots go through the cropper (free shape) before they're attached, and only
            // they can be sent view-once/twice.
            val openCamera = rememberCameraCapture(
                onPhoto = { viewModel.setPendingPhoto(it, fromCamera = true) },
                onVideo = viewModel::setPendingCameraVideo,
            )
            var previewing by remember { mutableStateOf<String?>(null) }
            var editingVideo by remember { mutableStateOf<String?>(null) }
            // Over a minute: the trimmer opens by itself (as in the post composer).
            LaunchedEffect(ui.pendingMustTrim) {
                if (ui.pendingMustTrim) ui.pendingMedia?.let { editingVideo = localVideoPath(it) }
            }
            editingVideo?.let { path ->
                VideoEditorDialog(
                    path = path,
                    onCancel = { editingVideo = null; if (ui.pendingMustTrim) viewModel.rejectUntrimmedPending() },
                    onDone = { out ->
                        editingVideo = null
                        when {
                            out != path -> viewModel.setPendingVideoFile(out)
                            ui.pendingMustTrim -> viewModel.rejectUntrimmedPending()
                        }
                    },
                )
            }
            previewing?.let { path ->
                FullscreenMediaViewer(
                    items = listOf(ViewerMedia(path, isVideo = true)),
                    startIndex = 0,
                    onDismiss = { previewing = null },
                    allowSave = false,
                )
            }
            val recrop = rememberRecropper(CropSpec.Photo) { viewModel.setPendingPhoto(it) }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                // Selected photo/video, shown above the field until sent or removed.
                ui.pendingMedia?.let { pm ->
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                // A video plays before it's sent, from a temp copy.
                                .clickable(enabled = pm.isVideo) { previewing = localVideoPath(pm) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (pm.isVideo) {
                                ui.pendingThumb?.let { frame ->
                                    AsyncImage(model = frame, contentDescription = null,
                                               contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                AppIcon(AppIcons.Play, size = 22.dp)
                            } else {
                                AsyncImage(model = pm.bytes, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        if (!pm.isVideo) {
                            TextButton(onClick = { recrop(pm.bytes) }) { AppIcon(AppIcons.Edit, size = 16.dp); Text(" Crop") }
                        } else {
                            TextButton(onClick = { editingVideo = localVideoPath(pm) }) { AppIcon(AppIcons.Edit, size = 16.dp); Text(" Edit") }
                        }
                        TextButton(onClick = { viewModel.clearAttachment() }) { AppIcon(AppIcons.Close, size = 16.dp); Text(" Remove") }
                    }
                    // Camera media can disappear after being seen, like Instagram's.
                    if (ui.pendingFromCamera) {
                        ViewModeChips(ui.pendingViewLimit, viewModel::setViewLimit)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        TextButton(onClick = { attachMenu = true }, enabled = !ui.sending && ui.pendingMedia == null) { AppIcon(AppIcons.Add) }
                        AppMenu(expanded = attachMenu, onDismiss = { attachMenu = false }) {
                            if (cameraAvailable()) {
                                // One camera: tap for a photo, hold for a video.
                                AppMenuItem("Camera", icon = AppIcons.Camera, onClick = { attachMenu = false; openCamera() })
                            }
                            AppMenuItem("Photo or Video", icon = AppIcons.Image, onClick = { attachMenu = false; viewModel.pickAttachment() })
                            AppMenuItem("GIF", icon = AppIcons.Gif, onClick = { attachMenu = false; showGif = true })
                        }
                    }
                    CompactTextField(
                        value = ui.input,
                        onValueChange = viewModel::onInputChange,
                        placeholder = { Text("Message…") },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = viewModel::send,
                        enabled = (ui.input.isNotBlank() || ui.pendingMedia != null) && !ui.sending,
                    ) { Text("Send") }
                }
            }
            if (showGif) {
                GifPickerSheet(
                    onPick = { viewModel.sendGif(it); showGif = false },
                    onDismiss = { showGif = false },
                )
            }
        }
    }

    // Edit dialog for own text messages.
    editing?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.text.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit message") },
            text = { OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.editMessage(target.id, draft.trim()); editing = null },
                    enabled = draft.isNotBlank() && draft.trim() != target.text,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    // Fullscreen photo/video viewer.
    // A view-once/twice photo or video, fetched for this one viewing; no saving.
    ui.viewing?.let { v ->
        v.mediaUrl?.let { url ->
            FullscreenMediaViewer(
                items = listOf(ViewerMedia(url, isVideo = v.type == "VIDEO")),
                startIndex = 0,
                onDismiss = viewModel::closeViewing,
                allowSave = false,
            )
        } ?: viewModel.closeViewing()
    }

    viewingMedia?.let { m ->
        FullscreenMedia(m, onDismiss = { viewingMedia = null })
    }

    if (ui.forwardSheetOpen) {
        // Sorted oldest first, the order they go out in.
        ForwardMessagesSheet(messageIds = ui.selectedIds.sorted(), onDone = viewModel::onForwardSheetClosed)
    }

    if (editingReactions) {
        EditQuickReactionsSheet(current = quickReactions, onSave = quickStore::set, onDismiss = { editingReactions = false })
    }

    reactingWithAny?.let { id ->
        ReactWithAnySheet(
            onPick = { emoji ->
                // Always sets it: toggling would remove a reaction that happens to match.
                val mine = ui.messages.firstOrNull { it.id == id }?.reactions?.firstOrNull { it.userId == viewModel.currentUserId }
                if (mine?.emoji != emoji) viewModel.toggleReaction(id, emoji)
            },
            onDismiss = { reactingWithAny = null },
        )
    }

    savingGif?.let { m ->
        SaveGifSheet(m.mediaUrl.orEmpty(), m.width, m.height, onDismiss = { savingGif = null })
    }
    reactorsFor?.let { id ->
        val msg = ui.messages.firstOrNull { it.id == id }
        if (msg == null || msg.reactions.isEmpty()) {
            reactorsFor = null
        } else {
            ReactorsSheet(
                reactions = msg.reactions,
                currentUserId = viewModel.currentUserId,
                userFor = { uid -> ui.conversation?.participants?.firstOrNull { it.user.id == uid }?.user },
                onRemoveMine = { msg.reactions.firstOrNull { it.userId == viewModel.currentUserId }?.let { viewModel.toggleReaction(id, it.emoji) } },
                onDismiss = { reactorsFor = null },
            )
        }
    }
}

/** Where a message sits in its run and whether a day separator goes above it. */
private class RowShape(val startsRun: Boolean, val endsRun: Boolean, val newDay: Boolean)

/**
 * [messages] is newest first, so "before" is the next index. A run is consecutive messages
 * from one sender inside the grouping window: they tuck together and only the last keeps a
 * full corner, which is what makes a chat read as a conversation rather than a stack of
 * identical cards. An event line between two messages splits them into separate runs.
 */
private fun rowShapes(messages: List<MessageResponse>): List<RowShape> = messages.mapIndexed { idx, msg ->
    val before = messages.getOrNull(idx + 1)
    val after = messages.getOrNull(idx - 1)
    RowShape(
        startsRun = before == null || before.type == "SYSTEM" || before.senderId != msg.senderId ||
            !withinGroupingWindow(before.time, msg.time),
        endsRun = after == null || after.type == "SYSTEM" || after.senderId != msg.senderId ||
            !withinGroupingWindow(msg.time, after.time),
        newDay = before == null || !sameDay(before.time, msg.time),
    )
}

@Composable
private fun FullscreenMedia(msg: MessageResponse, onDismiss: () -> Unit) {
    val url = msg.mediaUrl ?: return
    FullscreenMediaViewer(
        items = listOf(ViewerMedia(url, isVideo = msg.type == "VIDEO", isGif = msg.type == "GIF")),
        startIndex = 0,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    msg: MessageResponse,
    /** First of a run from this sender: gets the full top corner and the extra gap above. */
    startsRun: Boolean = true,
    /** Last of a run: keeps its tail corner, its timestamp and its receipt. */
    endsRun: Boolean = true,
    conv: ConversationDetail?,
    myColors: Colors12?,
    isMine: Boolean,
    receipt: Receipt,
    isLatestMine: Boolean,
    senderName: (Long) -> String?,
    reveal: Float,
    onReact: (String) -> Unit,
    quickReactions: List<String>,
    myReaction: String?,
    onEditReactions: () -> Unit,
    onReactWithAny: () -> Unit,
    onShowReactors: () -> Unit,
    onRetry: () -> Unit,
    onSave: (() -> Unit)?,
    onSaveGif: (() -> Unit)?,
    viewerId: Long,
    onOpenViewLimited: () -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)?,
    onOpenMedia: () -> Unit,
    sharedPost: ReviewResponse?,
    actions: PostActions,
    onOpenObject: (String, Long) -> Unit,
    onOpenThread: (Long) -> Unit,
    onShare: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
) {
    val dark = LocalIsDark.current
    var menuOpen by remember(msg.id) { mutableStateOf(false) }
    // Double-tap reacts with the first quick reaction; it never takes one away.
    // Double-tap: react with your first quick emoji, or, if you've already reacted (with
    // anything), take your reaction away. onReact with your current emoji toggles it off.
    val quickReact = {
        val first = quickReactions.firstOrNull()
        when {
            msg.isDeleted -> Unit
            myReaction != null -> onReact(myReaction)
            first != null -> onReact(first)
        }
    }
    // Your own bubbles take a colour, theirs stay neutral. A group's picture wins when it has
    // one (it is the conversation's identity); otherwise your profile picture; otherwise the
    // app's accent, so there is always a sensible colour.
    val hasPalette = conv != null && (if (dark) conv.primaryDark else conv.primaryLight).isNotBlank()
    val convColors = if (hasPalette) conv.colors().resolve(dark) else null
    val mineColors = convColors ?: myColors?.resolve(dark)
    val mineBg = mineColors?.primary ?: MaterialTheme.colorScheme.primary
    val mineFg = mineColors?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
    val incomingBg = MaterialTheme.colorScheme.surfaceVariant
    val incomingFg = MaterialTheme.colorScheme.onSurfaceVariant
    // Media and shared posts stand on their own against the page, no colored bubble behind them.
    val isMedia = !msg.isDeleted && !msg.mediaUrl.isNullOrBlank() &&
        (msg.type == "IMAGE" || msg.type == "GIF" || msg.type == "VIDEO")
    val bare = isMedia || (!msg.isDeleted && sharedPost != null)

    // Swipe-to-reply: drag right on theirs / left on yours; the bubble shifts, a reply arrow +
    // the message's exact time fade in behind it, and crossing the threshold fires a haptic.
    val haptics = LocalHapticFeedback.current
    val dragScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offsetX = remember(msg.id) { Animatable(0f) }
    var triggered by remember(msg.id) { mutableStateOf(false) }
    val thresholdPx = with(density) { 64.dp.toPx() }
    val maxPx = with(density) { 96.dp.toPx() }

    // A run is one block: 2dp between its messages, a full gap before a new one starts.
    Box(Modifier.fillMaxWidth().padding(top = if (startsRun) 8.dp else 2.dp)) {
        // Global time reveal: pinned to the right edge, uncovered as the row slides left.
        val revealProgress = (abs(reveal) / with(density) { 64.dp.toPx() }).coerceIn(0f, 1f)
        if (revealProgress > 0.02f) {
            Text(
                timeOnly(msg.time),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).alpha(revealProgress),
            )
        }
        Column(
            Modifier.fillMaxWidth().offset { IntOffset(reveal.roundToInt(), 0) }
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        ) {
            if (conv?.isGroup == true && !isMine && msg.senderId != null) {
                Text(senderName(msg.senderId) ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        Box(Modifier.fillMaxWidth()) {
            val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
            if (progress > 0.02f) {
                // A disc that fills in as the swipe nears the threshold, full once it will reply.
                val primary = MaterialTheme.colorScheme.primary
                Box(
                    Modifier.align(if (isMine) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 10.dp)
                        .graphicsLayer {
                            alpha = progress
                            val sc = 0.6f + 0.4f * progress
                            scaleX = sc
                            scaleY = sc
                        }
                        .size(30.dp).clip(CircleShape)
                        .background(if (progress >= 1f) primary else primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        AppIcons.Reply,
                        size = 18.dp,
                        tint = if (progress >= 1f) MaterialTheme.colorScheme.onPrimary else primary,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(if (isMine) Alignment.CenterEnd else Alignment.CenterStart)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .pointerInput(msg.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (triggered) onReply()
                                triggered = false
                                dragScope.launch { offsetX.animateTo(0f) }
                            },
                            onDragCancel = {
                                triggered = false
                                dragScope.launch { offsetX.animateTo(0f) }
                            },
                        ) { _, dragAmount ->
                            val clamped = (offsetX.value + dragAmount)
                                .let { if (isMine) it.coerceIn(-maxPx, 0f) else it.coerceIn(0f, maxPx) }
                            dragScope.launch { offsetX.snapTo(clamped) }
                            if (!triggered && abs(clamped) >= thresholdPx) {
                                triggered = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }
                    .widthIn(max = if (bare) 320.dp else 290.dp)
                    .clip(bubbleShape(isMine, startsRun, endsRun))
                    .then(if (bare) Modifier else Modifier.background(if (isMine) mineBg else incomingBg))
                    .combinedClickable(
                        onClick = { if (msg.failed) onRetry() },
                        onDoubleClick = quickReact,
                        onLongClick = { if (!msg.isDeleted) menuOpen = true },
                    )
                    .then(if (bare) Modifier else Modifier.padding(horizontal = 12.dp, vertical = 8.dp)),
            ) {
                if (msg.forwarded && !msg.isDeleted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 2.dp),
                    ) {
                        val tint = if (isMedia) MaterialTheme.colorScheme.onSurfaceVariant else (if (isMine) mineFg else incomingFg).copy(alpha = 0.7f)
                        AppIcon(AppIcons.Forward, size = 12.dp, tint = tint)
                        Text("Forwarded", style = MaterialTheme.typography.labelSmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = tint)
                    }
                }
                msg.replyPreview?.let { rp ->
                    val quoteTint = if (isMedia) MaterialTheme.colorScheme.onSurfaceVariant else (if (isMine) mineFg else incomingFg).copy(alpha = 0.75f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = if (isMedia) Modifier.padding(bottom = 2.dp) else Modifier,
                    ) {
                        AppIcon(AppIcons.Reply, size = 12.dp, tint = quoteTint)
                        Text(
                            rp.text ?: previewLabel(rp.type),
                            style = MaterialTheme.typography.labelSmall,
                            color = quoteTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (msg.isDeleted) {
                    Text("message deleted", style = MaterialTheme.typography.bodyMedium, color = (if (isMine) mineFg else incomingFg).copy(alpha = 0.6f))
                } else {
                    if (msg.viewLimit != null) {
                        ViewLimitedBubble(
                            msg = msg,
                            isMine = isMine,
                            viewerId = viewerId,
                            ink = if (isMine) mineFg else incomingFg,
                            onOpen = onOpenViewLimited,
                            onLongPress = { if (!msg.isDeleted) menuOpen = true },
                        )
                    } else if (!msg.mediaUrl.isNullOrBlank() && msg.type == "GIF") {
                        Box(
                            mediaSizeModifier(msg.width, msg.height).clip(RoundedCornerShape(16.dp)).mediaPlaceholder()
                                .combinedClickable(
                                    onClick = onOpenMedia,
                                    onDoubleClick = quickReact,
                                    onLongClick = { if (!msg.isDeleted) menuOpen = true },
                                )
                        ) {
                            GifImage(
                                url = msg.mediaUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            GiphyBadge(Modifier.align(Alignment.BottomEnd).padding(4.dp))
                        }
                    } else if (msg.pending && msg.localPreview != null) {
                        // Shown from the local file until the server's copy arrives; a video you
                        // just sent already plays for you from your phone.
                        var playingLocal by remember(msg.id) { mutableStateOf(false) }
                        Box(
                            mediaSizeModifier(msg.width, msg.height).clip(RoundedCornerShape(16.dp)).mediaPlaceholder()
                                .clickable(enabled = msg.localVideoPath != null) { playingLocal = true },
                        ) {
                            AsyncImage(model = msg.localPreview, contentDescription = null,
                                       contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (msg.type == "VIDEO") {
                                Box(
                                    Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center,
                                ) { AppIcon(AppIcons.Play, tint = Color.White, size = 30.dp) }
                                if (!msg.failed) {
                                    Row(
                                        Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(50))
                                            .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        CircularProgressIndicator(Modifier.size(10.dp), color = Color.White, strokeWidth = 1.5.dp)
                                        Text("Sending…", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        val local = msg.localVideoPath
                        if (playingLocal && local != null) {
                            FullscreenMediaViewer(
                                items = listOf(ViewerMedia(local, isVideo = true)),
                                startIndex = 0,
                                onDismiss = { playingLocal = false },
                                allowSave = false,
                            )
                        }
                    } else if (!msg.mediaUrl.isNullOrBlank() && msg.type == "IMAGE") {
                        AsyncImage(
                            model = msg.mediaUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = mediaSizeModifier(msg.width, msg.height).clip(RoundedCornerShape(16.dp)).mediaPlaceholder()
                                // The bubble's combinedClickable never sees these gestures: an
                                // inner clickable consumes them first, so it handles both here.
                                .combinedClickable(
                                    onClick = onOpenMedia,
                                    onDoubleClick = quickReact,
                                    onLongClick = { if (!msg.isDeleted) menuOpen = true },
                                ),
                        )
                    } else if (msg.type == "VIDEO" && !msg.mediaUrl.isNullOrBlank()) {
                        Box(
                            modifier = mediaSizeModifier(msg.width, msg.height).clip(RoundedCornerShape(16.dp))
                                .mediaPlaceholder()
                                .combinedClickable(
                                    onClick = onOpenMedia,
                                    onDoubleClick = quickReact,
                                    onLongClick = { if (!msg.isDeleted) menuOpen = true },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = msg.posterUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AppIcon(AppIcons.Play, tint = Color.White, size = 30.dp)
                            }
                        }
                    } else if (sharedPost != null) {
                        // A shared post/review, rendered like a feed card (a bit narrower).
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            PostCard(
                                post = sharedPost,
                                onOpenThread = onOpenThread,
                                onLike = actions::like,
                                onRepost = actions::repost,
                                onBookmark = actions::bookmark,
                                onReport = actions::report,
                                onOpenObject = onOpenObject,
                                onOpenProfile = onOpenProfile,
                                onShare = onShare,
                                showActions = false,
                            )
                        }
                    } else if (msg.shared?.card() != null) {
                        SharedObjectCard(msg.shared.card()!!, onClick = { onOpenObject(msg.shared.contentType, msg.shared.objectId) })
                    } else if (msg.shared != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppIcon(
                                contentIcon(msg.shared.contentType),
                                size = 16.dp,
                                tint = if (isMine) mineFg else incomingFg,
                            )
                            Text(
                                "Shared ${contentTypeLabel(msg.shared.contentType)}",
                                fontWeight = FontWeight.SemiBold,
                                color = if (isMine) mineFg else incomingFg,
                            )
                        }
                    }
                    if (!msg.text.isNullOrBlank()) {
                        Text(msg.text, color = if (isMine) mineFg else incomingFg)
                    }
                    if (msg.editedAt != null) {
                        Text("edited", style = MaterialTheme.typography.labelSmall, color = (if (isMine) mineFg else incomingFg).copy(alpha = 0.6f))
                    }
                }
            }
            AppMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                QuickReactionBar(
                    emojis = quickReactions,
                    mine = myReaction,
                    onPick = { e -> menuOpen = false; onReact(e) },
                    onMore = { menuOpen = false; onReactWithAny() },
                    onEdit = { menuOpen = false; onEditReactions() },
                )
                AppMenuItem("Reply", icon = AppIcons.Reply, onClick = { menuOpen = false; onReply() })
                onSave?.let { save -> AppMenuItem("Save to device", icon = AppIcons.Download, onClick = { menuOpen = false; save() }) }
                onSaveGif?.let { save -> AppMenuItem("Save GIF", icon = AppIcons.HeartBorder, onClick = { menuOpen = false; save() }) }
                if (!msg.text.isNullOrBlank()) {
                    AppMenuItem("Copy", icon = AppIcons.Copy, onClick = { menuOpen = false; onCopy() })
                }
                onEdit?.let { edit ->
                    AppMenuItem("Edit", icon = AppIcons.Edit, onClick = { menuOpen = false; edit() })
                }
                // View-once media stays with the people it was sent to.
                if (msg.id > 0 && msg.viewLimit == null) {
                    AppMenuItem("Forward", icon = AppIcons.Forward, onClick = { menuOpen = false; onForward() })
                }
                if (isMine) AppMenuItem("Delete", icon = AppIcons.Delete, destructive = true, onClick = { menuOpen = false; onDelete() })
            }
        }

        if (msg.reactions.isNotEmpty()) {
            // Tapping the reactions shows who reacted with what.
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onShowReactors),
            ) {
                msg.reactions.groupBy { it.emoji }.forEach { (emoji, list) ->
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        // The emoji big enough to read at a glance; the count stays small.
                        Text(emoji, fontSize = 20.sp)
                        if (list.size > 1) {
                            Text("${list.size}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // No per-message age here anymore: exact time is revealed by swiping, and cluster
        // separators mark the passage of time. Only the read receipt on your latest remains.
        // An optimistic bubble says so until the server confirms it.
        if (isMine && (msg.pending || msg.failed)) {
            Text(
                if (msg.failed) "Not sent · Tap to retry" else "Sending…",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (msg.failed) FontWeight.SemiBold else null,
                color = if (msg.failed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End)
                    .then(if (msg.failed) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRetry) else Modifier)
                    .padding(end = 14.dp, top = 2.dp, start = 6.dp, bottom = 2.dp),
            )
        }
        if (isMine && isLatestMine && !msg.pending && !msg.failed && receipt != Receipt.NONE) {
            Text(
                receiptLabel(receipt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        }
    }
}

/** Sizes a media bubble to the content's real aspect ratio (so it fills the rounded frame with
 *  no letterboxing): landscape/square capped by width, portrait capped by height. */
private fun mediaSizeModifier(width: Int, height: Int): Modifier {
    val aspect = if (width > 0 && height > 0) width.toFloat() / height else 1f
    return if (aspect >= 1f) Modifier.width(240.dp).aspectRatio(aspect)
    else Modifier.height(300.dp).aspectRatio(aspect)
}

private fun receiptLabel(r: Receipt) = when (r) {
    Receipt.READ -> "Read"
    Receipt.DELIVERED -> "Delivered"
    Receipt.SENT -> "Sent"
    Receipt.NONE -> ""
}

private fun previewLabel(type: String) = when (type) {
    "IMAGE" -> "Photo"
    "VIDEO" -> "Video"
    "GIF" -> "GIF"
    "SHARE" -> "Shared item"
    else -> "Message"
}


/**
 * A message row in the chat list. In selection mode a tick circle appears at the start and the
 * whole row becomes one tap target that ticks it, covering the bubble's own gestures.
 */
@Composable
private fun SelectableRow(
    selecting: Boolean,
    selected: Boolean,
    selectable: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!selecting) { content(); return }
    Box(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(start = 10.dp).size(24.dp), contentAlignment = Alignment.Center) {
                if (selectable) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) AppIcon(AppIcons.Check, size = 15.dp, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            Box(Modifier.weight(1f)) { content() }
        }
        if (selectable) {
            Box(Modifier.matchParentSize().clickable(onClick = onToggle))
        }
    }
}


/** "Today" / "Yesterday" / a date, sitting between days of conversation. */
@Composable
private fun DaySeparator(timestamp: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(
            dayLabel(timestamp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}


/**
 * Corners for a bubble in a run.
 *
 * The side facing the sender stays tight where the run continues, so a burst of messages reads
 * as one block; the last of a run gets its full corner back as the visual tail.
 */
private fun bubbleShape(isMine: Boolean, startsRun: Boolean, endsRun: Boolean): RoundedCornerShape {
    val round = 18.dp
    val tucked = 6.dp
    return if (isMine) {
        RoundedCornerShape(
            topStart = round,
            topEnd = if (startsRun) round else tucked,
            bottomEnd = if (endsRun) round else tucked,
            bottomStart = round,
        )
    } else {
        RoundedCornerShape(
            topStart = if (startsRun) round else tucked,
            topEnd = round,
            bottomEnd = round,
            bottomStart = if (endsRun) round else tucked,
        )
    }
}

/** A shared album/song/video/artist/event: its artwork and name on a wash of its own color, tap to open. */
@Composable
private fun SharedObjectCard(card: app.musicrant.data.catalog.CardData, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val resolved = card.colors?.resolve(dark)
    val tint = resolved?.primary ?: MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = if (dark) 0.22f else 0.14f).compositeOver(MaterialTheme.colorScheme.surface))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val wide = app.musicrant.data.catalog.ContentType.isWide(card.contentType)
        CatalogArtwork(card, modifier = if (wide) Modifier.height(54.dp).aspectRatio(16f / 9f) else Modifier.size(56.dp))
        Column(Modifier.weight(1f, fill = false)) {
            IconText(
                icon = contentIcon(card.contentType),
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.subtitle.isNotBlank()) {
                Text(
                    card.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AppIcon(AppIcons.ChevronRight, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A group event ("Ana added Bob"): centred, quiet, no bubble; not something to react to. */
@Composable
private fun SystemLine(text: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** "Keep in chat / View once / View twice" for a photo or video shot with the in-app camera. */
@Composable
private fun ViewModeChips(limit: Int?, onSelect: (Int?) -> Unit) {
    Row(
        Modifier.padding(start = 14.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf<Pair<String, Int?>>("Keep in chat" to null, "View once" to 1, "View twice" to 2).forEach { (label, value) ->
            val on = limit == value
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(16.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * A view-once/twice photo or video. Never a thumbnail (the file isn't on the device until it's
 * opened): a pill saying what it is and how many views are left. Your own shows "Sent"/"Opened";
 * one sent to you opens fullscreen on tap while views are left.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewLimitedBubble(
    msg: MessageResponse,
    isMine: Boolean,
    viewerId: Long,
    ink: Color,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val limit = msg.viewLimit ?: 1
    val kind = if (msg.type == "VIDEO") "Video" else "Photo"
    val openedBy = msg.views.values.count { it > 0 }
    val left = (limit - (msg.views[viewerId.toString()] ?: 0)).coerceAtLeast(0)
    val (status, canOpen) = when {
        msg.pending -> "Sending…" to false
        isMine -> (if (openedBy == 0) "Sent" else if (openedBy == 1) "Opened" else "Opened by $openedBy") to false
        left == 0 -> "No views left" to false
        else -> "Tap to view · $left ${if (left == 1) "view" else "views"} left" to true
    }
    Row(
        Modifier.clip(RoundedCornerShape(18.dp))
            .combinedClickable(enabled = true, onClick = { if (canOpen) onOpen() }, onLongClick = onLongPress)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(ink.copy(alpha = if (canOpen) 0.22f else 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(if (msg.type == "VIDEO") AppIcons.Play else AppIcons.Camera, size = 18.dp, tint = ink.copy(alpha = if (canOpen || isMine) 1f else 0.5f))
        }
        Column {
            Text(kind, color = ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text(status, color = ink.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
        }
    }
}
