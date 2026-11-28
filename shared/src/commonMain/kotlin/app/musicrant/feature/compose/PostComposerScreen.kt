package app.musicrant.feature.compose

import app.musicrant.ui.components.UserPicture
import app.musicrant.data.media.VideoStage
import app.musicrant.core.platform.videoInfo
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.MAX_VIDEO_MS
import app.musicrant.ui.components.VideoEditorDialog
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.components.localVideoPath
import app.musicrant.ui.components.rememberCameraCapture
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import app.musicrant.data.review.OrderingItemResponse
import app.musicrant.ui.components.ArtworkImage
import app.musicrant.ui.components.contentIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.core.platform.PlatformBackHandler
import app.musicrant.core.platform.cameraAvailable
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.messaging.GifPickerSheet
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.CatalogListRow
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.GifImage
import app.musicrant.ui.components.ImageCropperDialog
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import app.musicrant.ui.components.rememberRecropper
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage
import org.koin.compose.koinInject

/**
 * The post composer: you, and what you're writing, with the attachments right under the text
 * and the tools in a bar that sits on the keyboard. A post carries text plus up to four photos
 * and videos (in any order: hold one and drag to move it), OR one GIF, OR an ordered list.
 *
 * Editing a post is this same screen with the post already in it ([editWindowNote] says how long
 * editing stays open); its ranked list, if it has one, stays as posted.
 */
@Composable
fun PostComposerScreen(
    viewModel: PostComposerViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    userId: Long = 0,
    userName: String = "",
    userHandle: String = "",
    editWindowNote: String? = null,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    LaunchedEffect(ui.done) { if (ui.done) onDone() }

    val unsaved = if (ui.editing) ui.changed else ui.hasContent
    val leave = {
        when {
            ui.pickerOpen -> viewModel.closePicker()
            unsaved && !ui.submitting -> confirmDiscard = true
            else -> onBack()
        }
    }
    PlatformBackHandler(enabled = ui.pickerOpen || unsaved) { leave() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = leave) { Text(if (ui.pickerOpen) "Done" else "Cancel") }
                Text(
                    when {
                        ui.pickerOpen -> "Add to list"
                        ui.editing -> "Edit post"
                        else -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (!ui.pickerOpen) {
                    Button(
                        onClick = viewModel::submit,
                        enabled = ui.canSubmit,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        if (ui.submitting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text(if (ui.editing) "Save" else "Post", fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (ui.editing && !ui.pickerOpen && editWindowNote != null) {
                Text(
                    editWindowNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp),
                )
            }
            if (ui.pickerOpen) Picker(viewModel) else Composer(viewModel, userId, userName, userHandle)
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(if (ui.editing) "Discard changes?" else "Discard post?") },
            text = { Text(if (ui.editing) "The post stays as it was." else "What you've written and attached will be lost.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Composer(
    viewModel: PostComposerViewModel,
    userId: Long,
    userName: String,
    userHandle: String,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val profiles: ProfileRepository = koinInject()
    val picture by produceState<String?>(null, userId) {
        value = if (userId > 0) runCatching { profiles.profile(userId).profilePicture }.getOrNull() else null
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val openCamera = rememberCameraCapture(
        allowVideo = { true },
        onPhoto = viewModel::addPhoto,
        onVideo = viewModel::addVideoFile,
    )
    // A video (or photo) played full screen.
    var previewing by remember { mutableStateOf<ViewerMedia?>(null) }
    previewing?.let { m ->
        FullscreenMediaViewer(items = listOf(m), startIndex = 0, onDismiss = { previewing = null }, allowSave = false)
    }
    // The video open in the trimmer: its key, its file, and whether it has to be trimmed to post.
    var editingVideo by remember { mutableStateOf<Triple<Long, String, Boolean>?>(null) }
    LaunchedEffect(ui.mustTrim) {
        val key = ui.mustTrim ?: return@LaunchedEffect
        val v = ui.media.firstOrNull { it.key == key } as? DraftMedia.Video ?: return@LaunchedEffect
        editingVideo = Triple(key, localVideoPath(v.picked), true)
    }
    editingVideo?.let { (key, path, forced) ->
        VideoEditorDialog(
            path = path,
            onCancel = {
                editingVideo = null
                if (forced) viewModel.rejectUntrimmed(key)
            },
            onDone = { out ->
                editingVideo = null
                when {
                    out != path -> viewModel.replaceVideo(key, out)
                    forced -> viewModel.rejectUntrimmed(key)
                }
            },
        )
    }
    // Which photo the pencil opened the cropper on.
    var cropping by remember { mutableStateOf<Long?>(null) }
    val recrop = rememberRecropper(CropSpec.Photo) { bytes -> cropping?.let { viewModel.replacePhoto(it, bytes) }; cropping = null }
    val hasAttachment = ui.hasMedia || ui.hasOrdering

    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        ErrorBanner(ui.error)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UserPicture(picture, Modifier.size(44.dp))
            Column(Modifier.weight(1f)) {
                if (userName.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (userHandle.isNotBlank()) {
                            Text("@$userHandle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                // A roomy empty text area invites writing; once something is attached it shrinks
                // to the text, so the attachment sits right under it instead of mid-screen.
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = if (hasAttachment) 28.dp else 120.dp)) {
                    if (ui.text.isEmpty()) {
                        Text(
                            if (ui.hasOrdering) "Say something about your list…" else "What's the rant?",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = ui.text,
                        onValueChange = viewModel::setText,
                        enabled = !ui.submitting,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }

                // Attachments, right under the words they go with.
                if (ui.media.isNotEmpty()) {
                    MediaStrip(
                        ui = ui,
                        onMove = viewModel::moveMedia,
                        onRemove = viewModel::removeMedia,
                        onCrop = { p -> cropping = p.key; recrop(p.bytes) },
                        onTrim = { v -> editingVideo = Triple(v.key, localVideoPath(v.picked), false) },
                        onPlay = { previewing = it },
                    )
                }
                ui.gif?.let { g ->
                    Box(Modifier.padding(top = 12.dp)) {
                        Attachment(width = 260.dp, onRemove = viewModel::clearGif) {
                            GifImage(g.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
                if (ui.ordering.isNotEmpty()) {
                    OrderingEditor(viewModel)
                }
                if (ui.lockedOrdering.isNotEmpty()) {
                    LockedOrdering(ui.lockedOrdering)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    Toolbar(
        ui = ui,
        onCamera = openCamera,
        onGallery = viewModel::addMedia,
        onGif = viewModel::openGifPicker,
        onList = viewModel::openPicker,
    )

    if (ui.gifPickerOpen) {
        GifPickerSheet(onPick = viewModel::setGif, onDismiss = viewModel::closeGifPicker)
    }
}

/**
 * The attached photos and videos, in posting order. Hold one and drag it sideways to move it;
 * the others slide out of the way. Numbered once there's more than one, so the order is clear.
 */
@Composable
private fun MediaStrip(
    ui: ComposerState,
    onMove: (Int, Int) -> Unit,
    onRemove: (Long) -> Unit,
    onCrop: (DraftMedia.Photo) -> Unit,
    onTrim: (DraftMedia.Video) -> Unit,
    onPlay: (ViewerMedia) -> Unit,
) {
    val several = ui.media.size > 1
    val tileW = if (several) 150.dp else 260.dp
    val gap = 8.dp
    val stepPx = with(LocalDensity.current) { (tileW + gap).toPx() }
    var dragKey by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    // The drag handlers are set up once per piece; they read the live order through these.
    val media by rememberUpdatedState(ui.media)
    val move by rememberUpdatedState(onMove)

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = dragKey == null).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        ui.media.forEachIndexed { index, m ->
            key(m.key) {
                val dragging = dragKey == m.key
                Box(
                    Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (dragging) dragOffset else 0f
                            val sc = if (dragging) 1.06f else 1f
                            scaleX = sc
                            scaleY = sc
                            shadowElevation = if (dragging) 18f else 0f
                            shape = RoundedCornerShape(16.dp)
                        }
                        .pointerInput(m.key) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragKey = m.key; dragOffset = 0f },
                                onDragEnd = { dragKey = null; dragOffset = 0f },
                                onDragCancel = { dragKey = null; dragOffset = 0f },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.x
                                    val i = media.indexOfFirst { it.key == m.key }
                                    // Past halfway over a neighbour: swap, and keep the tile under the finger.
                                    if (dragOffset > stepPx / 2 && i in 0 until media.lastIndex) {
                                        move(i, i + 1)
                                        dragOffset -= stepPx
                                    } else if (dragOffset < -stepPx / 2 && i > 0) {
                                        move(i, i - 1)
                                        dragOffset += stepPx
                                    }
                                },
                            )
                        },
                ) {
                    MediaTile(
                        m = m,
                        width = tileW,
                        number = if (several) index + 1 else null,
                        stage = ui.videoStages[m.key],
                        onRemove = { onRemove(m.key) },
                        onCrop = onCrop,
                        onTrim = onTrim,
                        onPlay = onPlay,
                    )
                }
            }
        }
    }
    if (several) {
        Text(
            "Hold and drag to change the order",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** One attached photo or video: its preview, its place in the order, and its tools. */
@Composable
private fun MediaTile(
    m: DraftMedia,
    width: androidx.compose.ui.unit.Dp,
    number: Int?,
    stage: VideoStage?,
    onRemove: () -> Unit,
    onCrop: (DraftMedia.Photo) -> Unit,
    onTrim: (DraftMedia.Video) -> Unit,
    onPlay: (ViewerMedia) -> Unit,
) {
    val onEdit: (() -> Unit)? = when (m) {
        is DraftMedia.Photo -> ({ onCrop(m) })
        is DraftMedia.Video -> ({ onTrim(m) })
        is DraftMedia.Existing -> null
    }
    Attachment(width = width, onRemove = onRemove, onEdit = onEdit) {
        when (m) {
            is DraftMedia.Photo -> AsyncImage(model = m.bytes, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            is DraftMedia.Video -> VideoPreview(m.thumb, stage) { onPlay(ViewerMedia(localVideoPath(m.picked), isVideo = true)) }
            is DraftMedia.Existing ->
                if (m.media.kind == "video") VideoPreview(m.media.posterUrl, null) { onPlay(ViewerMedia(m.media.url, isVideo = true)) }
                else AsyncImage(model = m.media.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (number != null) {
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) { Text("$number", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
        }
    }
}

/** A video's still with a play button (tap to watch), and its early upload's progress. */
@Composable
private fun VideoPreview(frame: Any?, stage: VideoStage?, onPlay: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onPlay), Alignment.Center) {
        if (frame != null) AsyncImage(model = frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), Alignment.Center) {
            AppIcon(AppIcons.Play, tint = Color.White)
        }
        stage?.let {
            Row(
                Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (stage) {
                    VideoStage.Ready -> AppIcon(AppIcons.Check, tint = Color.White, size = 14.dp)
                    VideoStage.Failed -> AppIcon(AppIcons.Close, tint = Color.White, size = 14.dp)
                    else -> CircularProgressIndicator(Modifier.size(12.dp), color = Color.White, strokeWidth = 1.5.dp)
                }
                Text(stage.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** An edited post's ranked list: shown as posted, since lists can't be changed after posting. */
@Composable
private fun LockedOrdering(items: List<OrderingItemResponse>) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)).padding(vertical = 6.dp),
    ) {
        items.sortedBy { it.position }.forEach { item ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("${item.position}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                ArtworkImage(item.`object`?.image, contentIcon(item.contentType), Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                Text(item.`object`?.title.orEmpty(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        Text(
            "Lists can't be changed after posting.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** The tools, on the keyboard: camera, library, GIF, list; and how much room is left. */
@Composable
private fun Toolbar(ui: ComposerState, onCamera: () -> Unit, onGallery: () -> Unit, onGif: () -> Unit, onList: () -> Unit) {
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cameraAvailable()) ToolButton(AppIcons.Camera, "Camera", ui.canAddMedia, onCamera)
        ToolButton(AppIcons.Image, "Photo or video", ui.canAddMedia, onGallery)
        ToolButton(AppIcons.Gif, "GIF", !ui.hasOrdering && !ui.hasMedia, onGif)
        // A list can't be added to a post that's already out.
        if (!ui.editing) ToolButton(AppIcons.NumberedList, "Ordered list", !ui.hasMedia, onList)
        Spacer(Modifier.weight(1f))
        if (ui.media.isNotEmpty()) {
            Text(
                "${ui.media.size}/$MAX_POST_MEDIA",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        CharRing(ui.text.length, ui.textLimit)
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            icon, size = 24.dp,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        )
    }
}

/**
 * How full the post is, as a ring; the count only appears in the last 20 characters, and turns
 * red (negative) once over, which also disables Post.
 */
@Composable
private fun CharRing(length: Int, limit: Int) {
    if (length == 0) return
    val left = limit - length
    val color = when {
        left < 0 -> MaterialTheme.colorScheme.error
        left <= 20 -> Color(0xFFF5A623)
        else -> MaterialTheme.colorScheme.primary
    }
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (left <= 20) Text("$left", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = stroke)
            drawArc(color, -90f, 360f * (length.toFloat() / limit).coerceAtMost(1f), false, style = stroke)
        }
    }
}

/** An attached photo/video/GIF: a large rounded preview with remove (and, for photos, crop). */
@Composable
private fun Attachment(
    width: androidx.compose.ui.unit.Dp,
    onRemove: () -> Unit,
    onEdit: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Box(Modifier.width(width).aspectRatio(0.9f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        content()
        Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            onEdit?.let { OverlayButton(AppIcons.Edit, it) }
            OverlayButton(AppIcons.Close, onRemove)
        }
    }
}

@Composable
private fun OverlayButton(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, tint = Color.White, size = 16.dp) }
}

/** The ordered list being built: numbered rows you can reorder or drop, plus a way to add more. */
@Composable
private fun OrderingEditor(viewModel: PostComposerViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)).padding(vertical = 6.dp),
    ) {
        ui.ordering.forEachIndexed { i, card ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(22.dp),
                )
                CatalogArtwork(card, modifier = Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(card.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (card.subtitle.isNotBlank()) {
                        Text(card.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                SmallIcon(AppIcons.ArrowUp, i > 0) { viewModel.move(i, up = true) }
                SmallIcon(AppIcons.ArrowDown, i < ui.ordering.lastIndex) { viewModel.move(i, up = false) }
                SmallIcon(AppIcons.Close, true) { viewModel.removeFromOrdering(i) }
            }
        }
        TextButton(onClick = viewModel::openPicker, modifier = Modifier.padding(start = 4.dp)) {
            AppIcon(AppIcons.Add, size = 18.dp)
            Text("Add to list", modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        AppIcon(icon, size = 18.dp, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
    }
}

/** Search the catalog; tapping adds to the list (ticked if already on it). */
@Composable
private fun Picker(viewModel: PostComposerViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = ui.pickerQuery,
            onValueChange = viewModel::setPickerQuery,
            placeholder = { Text("Search albums, songs, videos…") },
            leadingIcon = { AppIcon(AppIcons.Search, size = 20.dp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (ui.ordering.isNotEmpty()) {
            Text(
                "${ui.ordering.size} on your list",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        PagedColumn(loadingMore = false, hasMore = false, onLoadMore = {}) {
            items(ui.pickerResults, key = { "${it.contentType}-${it.id}" }) { card ->
                val added = ui.ordering.any { it.contentType == card.contentType && it.id == card.id }
                Box {
                    CatalogListRow(card = card, onClick = { if (!added) viewModel.addToOrdering(card) })
                    if (added) {
                        AppIcon(
                            AppIcons.Check, size = 22.dp, tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
                        )
                    }
                }
            }
        }
    }
}
