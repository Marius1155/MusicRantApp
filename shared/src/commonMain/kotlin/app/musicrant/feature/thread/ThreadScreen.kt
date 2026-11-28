package app.musicrant.feature.thread

import app.musicrant.ui.components.CompactTextField
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.musicrant.feature.main.PostActions
import app.musicrant.feature.messaging.GifPickerSheet
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.CatalogListRow
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.PostCard
import app.musicrant.core.platform.cameraAvailable
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.rememberCroppedPhotoPicker
import app.musicrant.ui.components.rememberCameraCapture
import app.musicrant.ui.components.FullscreenMediaViewer
import app.musicrant.ui.components.ViewerMedia
import app.musicrant.ui.components.VideoEditorDialog
import app.musicrant.ui.components.localVideoPath
import app.musicrant.data.media.VideoStage
import coil3.compose.AsyncImage
import app.musicrant.ui.components.GifImage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import app.musicrant.data.review.ReviewResponse
import app.musicrant.feature.messaging.dayLabel
import app.musicrant.ui.components.PostMutations
import app.musicrant.ui.theme.StarGold
import kotlinx.coroutines.launch

@Composable
fun ThreadScreen(
    viewModel: ThreadViewModel,
    actions: PostActions,
    onBack: () -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit = {},
    onShare: (String, Long) -> Unit = { _, _ -> },
) {
    val ui by viewModel.ui.collectAsState()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = if (ui.pickerOpen) viewModel::closePicker else onBack) { AppIcon(AppIcons.Back) }
                Text(if (ui.pickerOpen) "Add to list" else "Thread", style = MaterialTheme.typography.titleMedium)
            }

            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    ui.pickerOpen -> OrderingPicker(viewModel)
                    ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    ui.post == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text(ui.error ?: "Not found", color = MaterialTheme.colorScheme.error)
                    }
                    else -> PagedColumn(
                        loadingMore = ui.loadingMore,
                        hasMore = ui.nextCursor != null,
                        onLoadMore = viewModel::loadMore,
                    ) {
                        val post = ui.post!!
                        val chain = ui.ancestors
                        // The conversation above, root first, tied together by a line through
                        // the avatars that runs down into the post this thread is about.
                        if (ui.ancestorsTruncated) item("more-above") { MoreAbove { chain.firstOrNull()?.let { onOpenThread(it.id) } } }
                        chain.forEachIndexed { i, ancestor ->
                            item("ancestor-${ancestor.id}") {
                                if (ancestor.isDeleted) {
                                    DeletedInChain(lineAbove = i > 0 || ui.ancestorsTruncated)
                                } else {
                                    PostCard(
                                        post = ancestor,
                                        onOpenThread = onOpenThread,
                                        onLike = actions::like,
                                        onRepost = actions::repost,
                                        onBookmark = actions::bookmark,
                                        onReport = actions::report,
                                        onOpenObject = onOpenObject,
                                        onOpenProfile = onOpenProfile,
                                        onShare = onShare,
                                        lineAbove = i > 0 || ui.ancestorsTruncated,
                                        lineBelow = true,
                                        showReplyingTo = false,
                                    )
                                }
                            }
                        }
                        if (ui.versions.size > 1) item("post-versions") {
                            ReviewVersions(ui.versions, currentId = post.id, onSelect = viewModel::selectVersion) { version ->
                                PostCard(
                                    post = version,
                                    onOpenThread = {},
                                    onLike = actions::like,
                                    onRepost = actions::repost,
                                    onBookmark = actions::bookmark,
                                    onReport = actions::report,
                                    onOpenObject = onOpenObject,
                                    onOpenProfile = onOpenProfile,
                                    onShare = onShare,
                                    expanded = true,
                                    showDivider = false,
                                )
                            }
                        } else item("post-${post.id}") {
                            PostCard(
                                post = post,
                                onOpenThread = {},  // already here
                                onLike = actions::like,
                                onRepost = actions::repost,
                                onBookmark = actions::bookmark,
                                onReport = actions::report,
                                onOpenObject = onOpenObject,
                                onOpenProfile = onOpenProfile,
                                onShare = onShare,
                                expanded = true,
                                lineAbove = chain.isNotEmpty(),
                                showReplyingTo = chain.isEmpty(),
                                showDivider = false,
                            )
                        }
                        item("replies-header") { RepliesHeader(post.commentsCount) }
                        items(ui.replies, key = { it.id }) { reply ->
                            // Every row here answers the post above, so "Replying to" would only
                            // repeat the header.
                            PostCard(
                                post = reply,
                                onOpenThread = onOpenThread,
                                onLike = actions::like,
                                onRepost = actions::repost,
                                onBookmark = actions::bookmark,
                                onReport = actions::report,
                                onOpenObject = onOpenObject,
                                onOpenProfile = onOpenProfile,
                                onShare = onShare,
                                showReplyingTo = false,
                            )
                        }
                        if (!ui.loading && ui.replies.isEmpty()) item("no-replies") {
                            Text(
                                "No replies yet. Start the conversation.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                            )
                        }
                    }
                }
            }

            if (!ui.pickerOpen) ReplyComposer(viewModel)
        }
    }

    if (ui.gifPickerOpen) {
        GifPickerSheet(onPick = viewModel::setGif, onDismiss = viewModel::closeGifPicker)
    }
}

/**
 * Where replies begin: a rule, an accent glyph and the count. Enough to split the conversation
 * above from the answers below without boxing anything in.
 */
@Composable
private fun RepliesHeader(count: Int) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon(AppIcons.Comment, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
            Text("Replies", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (count > 0) {
                Text("$count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/** A removed post inside a chain keeps its place (and the line) so the chain still reads. */
@Composable
private fun DeletedInChain(lineAbove: Boolean) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = 16.dp.toPx() + 20.dp.toPx()
            drawLine(lineColor, Offset(x, if (lineAbove) 0f else 12.dp.toPx()), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
        }.padding(start = 66.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
    ) {
        Text(
            "This post was deleted.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)).padding(12.dp),
        )
    }
}

/** The top of a chain too long to walk: tap to open the thread from its highest loaded post. */
@Composable
private fun MoreAbove(onClick: () -> Unit) {
    Text(
        "Show earlier replies",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 66.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

/** The compact reply bar: media/ordering attachments over a text field + send. */
@Composable
private fun ReplyComposer(viewModel: ThreadViewModel) {
    val ui by viewModel.ui.collectAsState()
    HorizontalDivider()
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Attachment previews (mutually exclusive: photos OR video OR gif OR an ordered list).
        if (ui.hasMedia) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.photos.forEachIndexed { i, p ->
                    MediaThumb(onRemove = { viewModel.removePhoto(i) }) {
                        AsyncImage(model = p.bytes, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                ui.video?.let { v ->
                    var previewing by remember { mutableStateOf(false) }
                    var editing by remember { mutableStateOf(false) }
                    // Over a minute: the trimmer opens by itself (the composer does the same).
                    LaunchedEffect(ui.videoMustTrim) { if (ui.videoMustTrim) editing = true }
                    MediaThumb(onRemove = viewModel::clearVideo) {
                        // Tap to play it (from the phone); the upload is already under way.
                        Box(Modifier.fillMaxSize().background(Color.Black).clickable { previewing = true }, Alignment.Center) {
                            ui.videoThumb?.let { frame ->
                                AsyncImage(model = frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            AppIcon(AppIcons.Play, tint = Color.White)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { editing = true }) { AppIcon(AppIcons.Edit, size = 16.dp); Text(" Edit") }
                        ui.videoStage?.let { stage ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(start = 12.dp)) {
                                when (stage) {
                                    VideoStage.Ready -> AppIcon(AppIcons.Check, size = 14.dp, tint = MaterialTheme.colorScheme.primary)
                                    VideoStage.Failed -> AppIcon(AppIcons.Close, size = 14.dp, tint = MaterialTheme.colorScheme.error)
                                    else -> CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                }
                                Text(stage.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (previewing) {
                        FullscreenMediaViewer(
                            items = listOf(ViewerMedia(localVideoPath(v), isVideo = true)),
                            startIndex = 0,
                            onDismiss = { previewing = false },
                            allowSave = false,
                        )
                    }
                    if (editing) {
                        val path = localVideoPath(v)
                        VideoEditorDialog(
                            path = path,
                            onCancel = { editing = false; if (ui.videoMustTrim) viewModel.rejectUntrimmedVideo() },
                            onDone = { out ->
                                editing = false
                                when {
                                    out != path -> viewModel.setVideoFile(out)
                                    ui.videoMustTrim -> viewModel.rejectUntrimmedVideo()
                                }
                            },
                        )
                    }
                }
                ui.gif?.let { g ->
                    MediaThumb(onRemove = viewModel::clearGif) {
                        GifImage(g.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        ui.ordering.forEachIndexed { i, card ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 6.dp))
                CatalogArtwork(card, modifier = Modifier.size(28.dp))
                Text(card.title, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { viewModel.move(i, up = true) }, enabled = i > 0) { AppIcon(AppIcons.ArrowUp, size = 16.dp) }
                TextButton(onClick = { viewModel.move(i, up = false) }, enabled = i < ui.ordering.lastIndex) { AppIcon(AppIcons.ArrowDown, size = 16.dp) }
                TextButton(onClick = { viewModel.removeFromOrdering(i) }) { AppIcon(AppIcons.Close, size = 16.dp) }
            }
        }

        ui.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val mediaAllowed = ui.ordering.isEmpty()
            // The app's camera: tap for a photo, hold for a video (video only while no photos are attached).
            val openCamera = rememberCameraCapture(
                allowVideo = { ui.photos.isEmpty() },
                onPhoto = viewModel::addPhoto,
                onVideo = viewModel::setVideoFile,
            )
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { menuOpen = true },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp),
                ) { AppIcon(AppIcons.Add) }
                AppMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    if (cameraAvailable()) {
                        AppMenuItem(
                            "Camera",
                            icon = AppIcons.Camera,
                            onClick = { menuOpen = false; openCamera() },
                            enabled = mediaAllowed && ui.gif == null && ui.video == null && ui.photos.size < 4,
                        )
                    }
                    AppMenuItem(
                        "Photo / Video",
                        icon = AppIcons.Image,
                        onClick = { menuOpen = false; viewModel.addMedia() },
                        enabled = mediaAllowed && ui.gif == null && ui.video == null && ui.photos.size < 4,
                    )
                    AppMenuItem(
                        "GIF",
                        icon = AppIcons.Gif,
                        onClick = { menuOpen = false; viewModel.openGifPicker() },
                        enabled = mediaAllowed && !ui.hasMedia,
                    )
                    AppMenuItem(
                        "Ordered list",
                        icon = AppIcons.NumberedList,
                        onClick = { menuOpen = false; viewModel.openPicker() },
                        enabled = !ui.hasMedia,
                    )
                }
            }

            CompactTextField(
                value = ui.replyText,
                onValueChange = viewModel::setReplyText,
                placeholder = { Text("Reply…") },
                modifier = Modifier.weight(1f),
            )
            // Sending never blocks the box: the reply goes up in the background (PostUploader).
            TextButton(onClick = viewModel::sendReply, enabled = ui.hasContent) {
                AppIcon(AppIcons.Send)
            }
        }
    }
}

/** A small square media preview with a remove (✕) chip. */
@Composable
private fun MediaThumb(onRemove: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))) {
        content()
        Box(
            Modifier.align(Alignment.TopEnd).padding(2.dp).size(20.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(AppIcons.Close, tint = Color.White, size = 16.dp)
        }
    }
}

@Composable
private fun OrderingPicker(viewModel: ThreadViewModel) {
    val ui by viewModel.ui.collectAsState()
    Column(Modifier.fillMaxSize()) {
        CompactTextField(
            value = ui.pickerQuery,
            onValueChange = viewModel::setPickerQuery,
            placeholder = { Text("Search music to add") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        PagedColumn(loadingMore = false, hasMore = false, onLoadMore = {}) {
            items(ui.pickerResults, key = { "${it.contentType}-${it.id}" }) { card ->
                CatalogListRow(card = card, onClick = { viewModel.addToOrdering(card) })
            }
        }
    }
}

/**
 * A re-reviewed review: every version by its author, oldest to newest. A timeline of the ratings
 * (with how much each take moved) sits over a pager of the reviews themselves, so you can swipe
 * through how their opinion changed. The settled page is the one whose replies show below.
 */
@Composable
private fun ReviewVersions(
    versions: List<ReviewResponse>,
    currentId: Long,
    onSelect: (Long) -> Unit,
    page: @Composable (ReviewResponse) -> Unit,
) {
    val deleted by PostMutations.deleted.collectAsState()
    val live = versions.filter { it.id !in deleted }
    if (live.isEmpty()) return
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = live.indexOfFirst { it.id == currentId }.coerceAtLeast(0)) { live.size }
    val latestLive by rememberUpdatedState(live)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { i -> latestLive.getOrNull(i)?.let { onSelect(it.id) } }
    }
    val selected = pager.currentPage.coerceIn(0, live.lastIndex)

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppIcon(AppIcons.History, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                if (selected == live.lastIndex) "Latest take" else "Earlier take",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "· ${selected + 1} of ${live.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text("Swipe to compare", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VersionTimeline(live, selected, onTap = { i -> scope.launch { pager.animateScrollToPage(i) } })
        HorizontalPager(state = pager, verticalAlignment = Alignment.Top, beyondViewportPageCount = 1) { i ->
            page(live[i])
        }
    }
}

/** One stop per version: its rating and day, joined by the change from the take before it. */
@Composable
private fun VersionTimeline(versions: List<ReviewResponse>, selected: Int, onTap: (Int) -> Unit) {
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        versions.forEachIndexed { i, v ->
            if (i > 0) {
                val delta = (v.stars ?: 0.0) - (versions[i - 1].stars ?: 0.0)
                Column(Modifier.padding(top = 2.dp).width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            delta > 0 -> "+${formatDelta(delta)}"
                            delta < 0 -> "−${formatDelta(-delta)}"
                            else -> "="
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            delta > 0 -> Color(0xFF2E9E5B)
                            delta < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
            }
            val on = i == selected
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { onTap(i) }.padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    AppIcon(AppIcons.Star, size = 13.dp, tint = if (on) StarGold else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        v.stars?.let { formatDelta(it) } ?: "–",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    dayLabel(v.dateCreated),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent),
                )
            }
        }
    }
}

/** 4.0 -> "4", 3.5 -> "3.5". */
private fun formatDelta(v: Double): String {
    val tenths = kotlin.math.round(v * 10).toLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
