package app.musicrant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.core.links.ShareLinks
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.review.MediaResponse
import app.musicrant.data.review.OrderingItemResponse
import app.musicrant.data.review.OrderingObject
import app.musicrant.data.review.PostAuthor
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.review.SubReviewResponse
import app.musicrant.data.review.SubReviewTopics
import app.musicrant.data.review.Tier
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.StarGold
import app.musicrant.ui.theme.resolve
import app.musicrant.ui.theme.textOn
import app.musicrant.ui.theme.readableStarOn
import androidx.compose.ui.graphics.compositeOver
import coil3.compose.AsyncImage
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private val AVATAR = 40.dp
private val GUTTER = 10.dp
private val SIDE = 12.dp

// In lists: the text is capped, and a review shows at most this many topic chips.
private const val FEED_TEXT_LINES = 8
private const val FEED_TOPIC_CHIPS = 4

/**
 * A post/review/reply with the full interaction row. Self-contained (optimistic toggles).
 *
 * In lists the body is capped (see [FEED_TEXT_LINES]) with a "Show more" that opens the post;
 * [expanded] shows everything, for the post a thread is about. [lineAbove]/[lineBelow] draw the
 * connector through the avatar column that ties a reply chain together in a thread.
 */
@Composable
fun PostCard(
    post: ReviewResponse,
    onOpenThread: (Long) -> Unit,
    onLike: (Long, Boolean) -> Unit,
    onRepost: (Long, Boolean) -> Unit,
    onBookmark: (Long, Boolean) -> Unit,
    onReport: (Long, String) -> Unit,
    onOpenObject: (contentType: String, id: Long) -> Unit,
    modifier: Modifier = Modifier,
    showActions: Boolean = true,
    showDivider: Boolean = true,
    onOpenProfile: (Long) -> Unit = {},
    onShare: (contentType: String, objectId: Long) -> Unit = { _, _ -> },
    pinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    expanded: Boolean = false,
    lineAbove: Boolean = false,
    lineBelow: Boolean = false,
    showReplyingTo: Boolean = true,
    /** Internal: drawing the inside of a [PendingPostCard]. */
    renderingPending: Boolean = false,
) {
    // A video post still going up (negative id): its own card, with nothing to act on yet.
    if (post.id < 0 && !renderingPending) {
        PendingPostCard(post, modifier)
        return
    }
    val currentUserId = LocalCurrentUserId.current
    val currentTier = LocalCurrentUserTier.current
    val onDelete = LocalDeletePost.current
    val openEditor = LocalEditPost.current
    val clipboard = LocalClipboardManager.current
    val deletedIds by PostMutations.deleted.collectAsState()
    val readyMedia by PostMutations.media.collectAsState()
    val edits by PostMutations.edited.collectAsState()
    if (post.id in deletedIds) return
    // An edit made this session wins over the copy this list was loaded with.
    @Suppress("NAME_SHADOWING")
    val post = edits[post.id] ?: post
    // A video post goes live while its transcode is still running; anything that has landed
    // since wins over what the post was created with.
    val postMedia = readyMedia[post.id] ?: post.media
    var liked by remember(post.id) { mutableStateOf(post.liked) }
    var bookmarked by remember(post.id) { mutableStateOf(post.bookmarked) }
    var reposted by remember(post.id) { mutableStateOf(post.reposted) }
    var menuOpen by remember(post.id) { mutableStateOf(false) }
    var reportOpen by remember(post.id) { mutableStateOf(false) }
    var editOpen by remember(post.id) { mutableStateOf(false) }
    var confirmDelete by remember(post.id) { mutableStateOf(false) }
    var viewerStart by remember(post.id) { mutableStateOf<Int?>(null) }
    val isOwn = currentUserId != null && currentUserId == post.userId
    val lineColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenThread(post.id) },
    ) {
        // Why this card is here: pinned on a profile, or liked by someone you follow.
        if (pinned) {
            ContextRow(AppIcons.Pin, "Pinned", MaterialTheme.colorScheme.primary)
        }
        if (showActions) post.likedBy?.let { liker ->
            ContextRow(
                AppIcons.Heart,
                likedByLabel(liker.displayName?.takeIf { it.isNotBlank() } ?: "@${liker.username}", liker.othersCount),
                MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onOpenProfile(liker.id) },
            )
        }

        // A review its author has since rewritten (DEAFENING re-review): the thread has the history.
        val reReviewed = showActions && !expanded && post.kind == "review" && post.versionsCount > 1
        if (reReviewed) {
            ContextRow(
                AppIcons.History,
                if (post.isLatest) "Re-reviewed · ${post.versionsCount} takes" else "Earlier take",
                MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onOpenThread(post.id) },
            )
        }

        val topPad = if (pinned || reReviewed || (showActions && post.likedBy != null)) 4.dp else 12.dp
        Row(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    // The thread connector runs through the avatar column: into the avatar from
                    // the post above, and out of it down to the post below.
                    val x = SIDE.toPx() + AVATAR.toPx() / 2
                    val w = 2.dp.toPx()
                    val gap = 4.dp.toPx()
                    if (lineAbove) drawLine(lineColor, Offset(x, 0f), Offset(x, topPad.toPx() - gap), w, StrokeCap.Round)
                    if (lineBelow) drawLine(lineColor, Offset(x, topPad.toPx() + AVATAR.toPx() + gap), Offset(x, size.height), w, StrokeCap.Round)
                }
                .padding(start = SIDE, end = SIDE, top = topPad, bottom = if (lineBelow) 4.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(GUTTER),
        ) {
            Avatar(post.author, post.userId, AVATAR, onClick = { onOpenProfile(post.userId) })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Header(
                    post = post,
                    onOpenProfile = onOpenProfile,
                    menu = {
                        if (!renderingPending) Box {
                            Icon(
                                AppIcons.MoreHoriz, contentDescription = "More",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { menuOpen = true }.padding(start = 12.dp).size(22.dp),
                            )
                            AppMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                                AppMenuItem("Share", icon = AppIcons.Share, onClick = { menuOpen = false; onShare("reviews", post.id) })
                                copyText(post)?.let { text ->
                                    AppMenuItem("Copy text", icon = AppIcons.Copy, onClick = {
                                        menuOpen = false; clipboard.setText(AnnotatedString(text))
                                    })
                                }
                                AppMenuItem("Copy link", icon = AppIcons.Link, onClick = {
                                    menuOpen = false; clipboard.setText(AnnotatedString(ShareLinks.urlFor("reviews", post.id)!!))
                                })
                                if (isOwn && post.kind != "repost" && canStillEdit(post.dateCreated, currentTier)) {
                                    AppMenuItem("Edit", icon = AppIcons.Edit, onClick = {
                                        menuOpen = false
                                        // Posts and replies open the full editor (text and media); a review edits in the sheet.
                                        if (post.kind == "review") editOpen = true else openEditor(post.copy(media = postMedia))
                                    })
                                }
                                if (onTogglePin != null) {
                                    AppMenuItem(if (pinned) "Unpin" else "Pin to profile", icon = AppIcons.Pin, onClick = { menuOpen = false; onTogglePin() })
                                }
                                if (isOwn) {
                                    AppMenuItem("Delete", icon = AppIcons.Delete, destructive = true, onClick = { menuOpen = false; confirmDelete = true })
                                } else {
                                    AppMenuItem("Report", icon = AppIcons.Flag, destructive = true, onClick = { menuOpen = false; reportOpen = true })
                                }
                            }
                        }
                    },
                )

                if (showReplyingTo) post.parent?.let { parent ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppIcon(AppIcons.Reply, size = 13.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Replying to ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            handleOf(parent.author, parent.userId),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpenProfile(parent.userId) },
                        )
                    }
                }

                PostBody(post = post, expanded = expanded, onOpenThread = onOpenThread, onOpenObject = onOpenObject)

                post.ordering?.takeIf { it.isNotEmpty() }?.let { ordering ->
                    OrderingGrid(ordering, onOpenObject, modifier = Modifier.padding(top = 2.dp))
                }
                postMedia.takeIf { it.isNotEmpty() }?.let { media ->
                    PostMedia(media, modifier = Modifier.padding(top = 2.dp)) { start -> viewerStart = start }
                }
                post.repostOf?.let { original ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppIcon(AppIcons.Repeat, size = 13.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("reposted ${handleOf(original.author, original.userId)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Quote the original (reviewed object, title, stars, text, ordering, media).
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PostCard(
                            post = original,
                            onOpenThread = onOpenThread,
                            onLike = onLike,
                            onRepost = onRepost,
                            onBookmark = onBookmark,
                            onReport = onReport,
                            onOpenObject = onOpenObject,
                            showActions = false,
                            showDivider = false,
                            onOpenProfile = onOpenProfile,
                            onShare = onShare,
                        )
                    }
                }

                if (showActions) {
                    val idle = MaterialTheme.colorScheme.onSurfaceVariant
                    val active = MaterialTheme.colorScheme.primary
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Action(if (liked) AppIcons.Heart else AppIcons.HeartBorder, post.likesCount + delta(liked, post.liked), if (liked) active else idle) {
                            liked = !liked; onLike(post.id, liked)
                        }
                        Action(AppIcons.Comment, post.commentsCount, idle) { onOpenThread(post.id) }
                        Action(AppIcons.Repeat, post.repostsCount + delta(reposted, post.reposted), if (reposted) active else idle) {
                            reposted = !reposted; onRepost(post.id, reposted)
                        }
                        Action(if (bookmarked) AppIcons.Bookmark else AppIcons.BookmarkBorder, post.bookmarksCount + delta(bookmarked, post.bookmarked), if (bookmarked) active else idle) {
                            bookmarked = !bookmarked; onBookmark(post.id, bookmarked)
                        }
                        // Same as Share in the ⋯ menu: opens the share sheet for this post.
                        Action(AppIcons.Share, 0, idle) { onShare("reviews", post.id) }
                    }
                    // Twitter's rule: the link appears when the author continued the post
                    // themselves, so the rest of what they said is one tap away.
                    if (!expanded && post.authorReplied) {
                        Text(
                            "Show this thread",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpenThread(post.id) }.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
        if (showDivider && !lineBelow) HorizontalDivider()
    }

    if (reportOpen) {
        ReportSheet(
            subject = "${if (post.kind == "review") "Review" else "Post"} by ${handleOf(post.author, post.userId)}",
            reasons = POST_REPORT_REASONS,
            onSubmit = { reason -> onReport(post.id, reason) },
            onDismiss = { reportOpen = false },
        )
    }

    if (editOpen) {
        EditPostSheet(post = post, tier = currentTier, onDismiss = { editOpen = false })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (post.kind == "review") "Delete review?" else "Delete post?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; PostMutations.markDeleted(post.id); onDelete(post.id) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    viewerStart?.let { start ->
        FullscreenMediaViewer(
            items = postMedia.map { ViewerMedia(it.url, isVideo = it.kind == "video", isGif = it.kind == "gif") },
            startIndex = start,
            onDismiss = { viewerStart = null },
        )
    }
}

private val POST_REPORT_REASONS = listOf(
    "Spam",
    "Harassment or hate",
    "Explicit or violent content",
    "Spoilers or misleading",
    "Something else",
)

/** A "Pinned" / "Liked by" line: its glyph right-aligned under the avatar column, text beside. */
@Composable
private fun ContextRow(icon: ImageVector, text: String, color: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE, top = 10.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GUTTER),
    ) {
        Box(Modifier.width(AVATAR), contentAlignment = Alignment.CenterEnd) { AppIcon(icon, size = 14.dp, tint = color) }
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One line: name, badges, then "@handle · age" in the quieter color, and the overflow menu. On
 * one line the text starts right beside the avatar instead of a line below it.
 */
@Composable
private fun Header(post: ReviewResponse, onOpenProfile: (Long) -> Unit, menu: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // When space runs out the handle gives way before the name does.
            Text(
                nameOf(post.author, post.userId),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clickable { onOpenProfile(post.userId) },
            )
            TierBadge(post.author)
            if (post.author?.isFounder == true) Badge("★ Founder", MaterialTheme.colorScheme.tertiary)
            Text(
                postMeta(post.author, post.userId, post.dateCreated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.6f, fill = false),
            )
        }
        menu()
    }
}

/**
 * A review's plate (the object, the rating and the topic ratings together), then the title and
 * text. In lists the text is capped and the topics shown as chips; whatever that leaves out ends
 * in "Show more".
 */
@Composable
private fun PostBody(
    post: ReviewResponse,
    expanded: Boolean,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
) {
    val hasObject = post.kind == "review" && post.contentType != null && post.objectId != null
    var plateCut = false
    if (hasObject) {
        plateCut = ReviewedObjectCard(
            contentType = post.contentType!!,
            objectId = post.objectId!!,
            obj = post.reviewedObject,
            stars = post.stars,
            subs = post.subreviews,
            expanded = expanded,
            onOpenObject = onOpenObject,
        )
    }

    // Reviews without an object (never expected, but possible) keep the rating by the title.
    val starsInTitleRow = post.stars.takeIf { !hasObject }
    if (post.title.isNotBlank() || starsInTitleRow != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (post.title.isNotBlank()) {
                Text(
                    post.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            starsInTitleRow?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    AppIcon(AppIcons.Star, tint = StarGold, size = 13.dp)
                    Text(stars(it), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    var textCut by remember(post.id, post.text) { mutableStateOf(false) }
    if (post.text.isNotBlank()) {
        Text(
            post.text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else FEED_TEXT_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { textCut = it.hasVisualOverflow },
        )
    }

    if (!expanded && (textCut || plateCut)) {
        Text(
            "Show more",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onOpenThread(post.id) },
        )
    }
}

/**
 * The topic ratings inside a review's plate. In lists: compact chips (topic, star, score), at most
 * [FEED_TOPIC_CHIPS] and a "+N" for the rest. Expanded: one row per topic with its note.
 * Returns true when something (a topic or a note) was left for the full view.
 */
@Composable
private fun TopicRatings(
    subs: List<SubReviewResponse>,
    contentType: String?,
    starColor: Color,
    ink: Color,
    expanded: Boolean,
): Boolean {
    val ordered = subs.sortedBy { it.position }
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ordered.forEach { sub ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            SubReviewTopics.label(contentType, sub.topic),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = ink,
                            modifier = Modifier.weight(1f),
                        )
                        StarRow(sub.stars, color = starColor, size = 11.dp)
                        Text(stars(sub.stars), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ink)
                    }
                    if (sub.text.isNotBlank()) {
                        Text(sub.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        return false
    }
    val shown = ordered.take(FEED_TOPIC_CHIPS)
    val hidden = ordered.size - shown.size
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { sub ->
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = 0.06f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    SubReviewTopics.label(contentType, sub.topic),
                    style = MaterialTheme.typography.labelMedium,
                    color = ink,
                    maxLines = 1,
                )
                AppIcon(AppIcons.Star, size = 11.dp, tint = starColor)
                Text(stars(sub.stars), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ink)
            }
        }
        if (hidden > 0) {
            Text(
                "+$hidden",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = 0.06f)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
    return hidden > 0 || ordered.any { it.text.isNotBlank() }
}

/** What "Copy text" puts on the clipboard: the title and text, or null when there's neither. */
private fun copyText(post: ReviewResponse): String? =
    listOf(post.title, post.text).filter { it.isNotBlank() }.joinToString("\n\n").ifBlank { null }

/** Everyone gets 5 minutes to fix a post; LOUD and DEAFENING get an hour (mirrors the API). */
@OptIn(ExperimentalTime::class)
internal fun canStillEdit(iso: String?, tier: String): Boolean {
    val created = iso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
    return (Clock.System.now() - created).inWholeSeconds < editWindowSeconds(tier)
}

internal fun editWindowSeconds(tier: String): Long = if (tier == Tier.FREE) 5 * 60L else 60 * 60L

/** Post media: a grid of 1–4 photos and videos, a lone video's poster, or an animated gif. */
@Composable
private fun PostMedia(media: List<MediaResponse>, modifier: Modifier, onOpen: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val first = media.first()
    when {
        media.size == 1 && first.kind == "gif" -> Box(
            modifier.fillMaxWidth().aspectRatio(mediaAspect(first)).clip(shape).mediaPlaceholder().clickable { onOpen(0) },
        ) {
            GifImage(first.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            GifMark(Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        media.size == 1 && first.kind == "video" -> Box(
            modifier.fillMaxWidth().aspectRatio(mediaAspect(first)).clip(shape).mediaPlaceholder().clickable { onOpen(0) },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(model = first.posterUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), Alignment.Center) {
                AppIcon(AppIcons.Play, tint = Color.White, size = 30.dp)
            }
        }
        else -> PhotoGrid(media, modifier, shape, onOpen)
    }
}

@Composable
private fun PhotoGrid(media: List<MediaResponse>, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, onOpen: (Int) -> Unit) {
    val gap = Arrangement.spacedBy(4.dp)
    when (media.size) {
        1 -> Photo(media[0], modifier.fillMaxWidth().aspectRatio(mediaAspect(media[0])).clip(shape)) { onOpen(0) }
        2 -> Row(modifier.fillMaxWidth(), gap) {
            Photo(media[0], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(0) }
            Photo(media[1], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(1) }
        }
        3 -> Row(modifier.fillMaxWidth(), gap) {
            Photo(media[0], Modifier.weight(2f).aspectRatio(1f).clip(shape)) { onOpen(0) }
            Column(Modifier.weight(1f), gap) {
                Photo(media[1], Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)) { onOpen(1) }
                Photo(media[2], Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)) { onOpen(2) }
            }
        }
        else -> Column(modifier.fillMaxWidth(), gap) {
            Row(Modifier.fillMaxWidth(), gap) {
                Photo(media[0], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(0) }
                Photo(media[1], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(1) }
            }
            Row(Modifier.fillMaxWidth(), gap) {
                Photo(media[2], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(2) }
                Photo(media[3], Modifier.weight(1f).aspectRatio(1f).clip(shape)) { onOpen(3) }
            }
        }
    }
}

/** One cell of the grid: a photo, or (posts can mix them) a video's poster with a play mark. */
@Composable
private fun Photo(m: MediaResponse, modifier: Modifier, onClick: () -> Unit) {
    if (m.kind != "video") {
        AsyncImage(model = m.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.mediaPlaceholder().clickable(onClick = onClick))
        return
    }
    Box(modifier.mediaPlaceholder().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        AsyncImage(model = m.posterUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), Alignment.Center) {
            AppIcon(AppIcons.Play, tint = Color.White, size = 22.dp)
        }
    }
}

@Composable
private fun GifMark(modifier: Modifier) {
    Text(
        "GIPHY", style = MaterialTheme.typography.labelSmall, color = Color.White,
        modifier = modifier.clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/**
 * Aspect the card draws the media at.
 *
 * Landscape keeps its own shape so a wide photo is not cropped into a box. Portrait is drawn
 * square instead of running the full height of the feed: the width is kept and the height cut
 * to match, so a tall clip takes one screenful of room rather than three.
 */
private fun mediaAspect(m: MediaResponse): Float {
    if (m.width <= 0 || m.height <= 0) return 1f
    val aspect = m.width.toFloat() / m.height
    return if (aspect >= 1f) aspect.coerceAtMost(1.9f) else 1f
}



/** Circular avatar: the profile picture, else the gray person placeholder. */
@Composable
private fun Avatar(author: PostAuthor?, userId: Long, diameter: Dp, onClick: () -> Unit) {
    UserPicture(
        author?.profilePicture,
        Modifier.size(diameter).clip(CircleShape).clickable(onClick = onClick),
        contentDescription = author?.username,
    )
}

@Composable
private fun TierBadge(author: PostAuthor?) {
    val label = when (author?.subscriptionTier) {
        "basic" -> "LOUD"
        "pro" -> "DEAFENING"
        else -> return
    }
    Badge(label, MaterialTheme.colorScheme.primary)
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        // Derived from this badge's own fill. onPrimary is the accent's foreground, so on a
        // badge filled with anything else (the Founder badge's tertiary) it was a coin flip.
        color = textOn(color),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * An ordering rendered as an image-forward, wrapping grid: each item is a tile with the
 * cover/thumbnail as the focal point and the title (+ artists, where relevant) beneath. Wide
 * 16:9 thumbnails for videos, square for everything else, round for artists.
 */
/** Types whose card carries an artist credit under the title. */
private val ORDERING_TYPES_WITH_ARTISTS = setOf("projects", "songs", "music_videos", "covers")

/** Types whose artwork is 16:9 rather than square. */
private val ORDERING_WIDE_TYPES = setOf("music_videos", "performance_videos")

@Composable
private fun ReviewedObjectCard(
    contentType: String,
    objectId: Long,
    obj: OrderingObject?,
    stars: Double?,
    subs: List<SubReviewResponse>,
    expanded: Boolean,
    onOpenObject: (String, Long) -> Unit,
): Boolean {
    val title = obj?.title?.takeIf { it.isNotBlank() } ?: contentTypeLabel(contentType)
    val artists = obj?.artists?.joinToString(", ") { it.name }.orEmpty()
    val dark = LocalIsDark.current
    val resolved = obj?.colors?.resolve(dark)

    // The card is tinted with the reviewed thing's own color rather than a flat gray. It stays a
    // wash, not a fill: the text keeps the page's contrast, and the accent bar carries the hue.
    val tint = resolved?.primary ?: MaterialTheme.colorScheme.onSurface
    val washAlpha = if (dark) 0.22f else 0.14f
    // The stars take the entity's star color when it reads on the wash; the number reads in the
    // same ink as the title.
    val starColor = plateStarColor(resolved, tint.copy(alpha = washAlpha).compositeOver(MaterialTheme.colorScheme.background))
    val ink = MaterialTheme.colorScheme.onSurface

    // Videos are 16:9 and get cropped to mush in a square; artists are round; everything else
    // is square art. The frame follows the picture instead of forcing one shape on all types.
    val wide = contentType in ORDERING_WIDE_TYPES
    val artShape = when (contentType) {
        ContentType.ARTISTS -> CircleShape
        ContentType.EVENTS, ContentType.EVENT_SERIES -> RoundedCornerShape(10.dp)
        else -> RoundedCornerShape(8.dp)
    }
    val artWidth = if (wide) 96.dp else 60.dp
    val artHeight = if (wide) 54.dp else 60.dp

    var topicsCut = false
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = washAlpha).compositeOver(MaterialTheme.colorScheme.background)),
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { orderingTarget(contentType, objectId, obj).let { onOpenObject(it.first, it.second) } }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(
            obj?.image, contentIcon(contentType),
            Modifier.size(width = artWidth, height = artHeight).clip(artShape), title,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // The glyph says what kind of thing this is; spelling it out as well was noise.
            IconText(
                icon = contentIcon(contentType),
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (artists.isNotBlank()) {
                Text(
                    artists,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The verdict lives with the thing it judges, instead of floating above the review text.
        if (stars != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    stars(stars),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                )
                StarRow(stars, color = starColor, size = 10.dp)
            }
        }
        AppIcon(AppIcons.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
    }
    // The topic ratings belong to the same verdict, so they share its plate.
    if (subs.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(horizontal = 10.dp), color = ink.copy(alpha = 0.08f))
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
            topicsCut = TopicRatings(subs, contentType, starColor, ink, expanded)
        }
    }
    }
    return topicsCut
}

@Composable
private fun OrderingGrid(
    ordering: List<OrderingItemResponse>,
    onOpenObject: (String, Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ordering.sortedBy { it.position }.forEachIndexed { i, item ->
            OrderingTile(index = i + 1, item = item, onOpenObject = onOpenObject)
        }
    }
}

@Composable
private fun OrderingTile(index: Int, item: OrderingItemResponse, onOpenObject: (String, Long) -> Unit) {
    val obj = item.`object`
    val title = obj?.title?.takeIf { it.isNotBlank() } ?: contentTypeLabel(item.contentType)
    val artists = obj?.artists?.joinToString(", ") { it.name }.orEmpty()
    val wide = item.contentType in ORDERING_WIDE_TYPES
    val shape = if (item.contentType == "artists") CircleShape else RoundedCornerShape(8.dp)
    val tileWidth = if (wide) 150.dp else 104.dp
    Column(
        modifier = Modifier.width(tileWidth).clickable {
            orderingTarget(item.contentType, item.objectId, item.`object`).let { onOpenObject(it.first, it.second) }
        },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (wide) 16f / 9f else 1f)
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkImage(obj?.image, contentIcon(item.contentType), Modifier.fillMaxSize(), title)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text("$index", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        IconText(
            icon = contentIcon(item.contentType),
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.contentType in ORDERING_TYPES_WITH_ARTISTS && artists.isNotBlank()) {
            Text(artists, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Action(icon: ImageVector, count: Int, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        if (count > 0) Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Local toggle vs server's initial state -> how much to add/subtract from the shown count. */
private fun delta(current: Boolean, initial: Boolean): Int = (if (current) 1 else 0) - (if (initial) 1 else 0)

private fun likedByLabel(name: String, othersCount: Int): String = when {
    othersCount <= 0 -> "Liked by $name"
    othersCount == 1 -> "Liked by $name and 1 other"
    else -> "Liked by $name and $othersCount others"
}

private fun nameOf(author: PostAuthor?, userId: Long): String =
    author?.displayName?.takeIf { it.isNotBlank() } ?: author?.username ?: "user$userId"

private fun handleOf(author: PostAuthor?, userId: Long): String =
    author?.username?.let { "@$it" } ?: "@user$userId"

/** "@user · 2h" — the handle plus the post's age. */
private fun postMeta(author: PostAuthor?, userId: Long, iso: String?): String {
    val age = postAge(iso)
    val handle = handleOf(author, userId)
    return if (age.isBlank()) handle else "$handle · $age"
}

/** Age like now / 5 min / 6h / 2d, then dd/mm/yyyy once older than 6 days. */
@OptIn(ExperimentalTime::class)
private fun postAge(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val secs = (Clock.System.now() - instant).inWholeSeconds
    return when {
        secs < 60 -> "now"
        secs < 3600 -> "${secs / 60} min"
        secs < 86_400 -> "${secs / 3600}h"
        secs < 604_800 -> "${secs / 86_400}d"
        else -> {
            val parts = iso.substringBefore('T').split('-')
            if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else iso.substringBefore('T')
        }
    }
}

private fun stars(v: Double): String {
    val r = (v * 10).toLong(); return "${r / 10}.${r % 10}"
}

/** Songs have no detail view; tapping one opens its project (carried on the ordering object). */
/** Songs have their own page now, so every reference opens the object it actually names. */
private fun orderingTarget(contentType: String, objectId: Long, obj: OrderingObject?): Pair<String, Long> =
    contentType to objectId



/**
 * Star color on an entity-tinted plate: its primary star color if that still reads on [bg],
 * then its secondary one, else a gold chosen for [bg]. Keeps the entity's own color whenever it
 * works, and never draws near-black stars on a dark wash.
 */
@Composable
private fun plateStarColor(resolved: app.musicrant.ui.theme.ResolvedColors?, bg: Color): Color =
    if (resolved == null) StarGold else readableStarOn(bg, listOf(resolved.primaryStar, resolved.secondaryStar))


/**
 * Your own video post while it finishes uploading and processing: the post as it will look,
 * playing from your phone, under a "Posting…" line; no likes/replies until it's really up.
 */
@Composable
private fun PendingPostCard(post: ReviewResponse, modifier: Modifier) {
    Column(modifier) {
        Row(
            Modifier.padding(start = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(
                "Posting…",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PostCard(
            post = post,
            onOpenThread = {},
            onLike = { _, _ -> },
            onRepost = { _, _ -> },
            onBookmark = { _, _ -> },
            onReport = { _, _ -> },
            onOpenObject = { _, _ -> },
            showActions = false,
            renderingPending = true,
        )
    }
}
