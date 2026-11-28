package app.musicrant.feature.messaging

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.CompactTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.core.links.ShareLinks
import app.musicrant.core.platform.shareExternally
import app.musicrant.data.catalog.Colors12
import app.musicrant.data.catalog.colors
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.ShareRequest
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.search.SearchRepository
import app.musicrant.ui.components.LocalCurrentUserId
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** The server fans a share out to at most this many conversations. */
private const val MAX_TARGETS = 20
private const val FOLLOWING_PAGES = 5

/**
 * Someone (or a group) to send to. A person you already have a DM with carries its
 * [conversationId]; anyone else gets a DM opened on send.
 */
private data class ShareTarget(
    val key: String,
    val name: String,
    val handle: String?,
    val picture: String?,
    val userId: Long? = null,
    val conversationId: Long? = null,
    val colors: Colors12? = null,
)

/**
 * Share a post (or other entity) into DMs, or out of the app.
 *
 * Nothing selected: the bottom bar offers Copy link / Share via. Once anyone is picked it turns
 * into a message field + Send. The bar is pinned to the visible bottom of the sheet in both the
 * half and full height, so the actions never sit below the fold.
 */
@Composable
fun ShareSheet(contentType: String, objectId: Long, onDone: () -> Unit) {
    val messaging: MessagingRepository = koinInject()
    PeopleSheet(
        title = "Share",
        link = ShareLinks.urlFor(contentType, objectId),
        send = { ids, caption -> messaging.share(ShareRequest(contentType, objectId, ids, caption)) },
        onDone = onDone,
    )
}

/**
 * Forward messages (any kind, several at once) to people and groups, with the same picker as
 * sharing. There's no public link for a message, so the bar asks for a pick until one is made.
 */
@Composable
fun ForwardMessagesSheet(messageIds: List<Long>, onDone: (sent: Boolean) -> Unit) {
    val messaging: MessagingRepository = koinInject()
    var sent by remember { mutableStateOf(false) }
    PeopleSheet(
        title = if (messageIds.size == 1) "Forward" else "Forward ${messageIds.size} messages",
        link = null,
        send = { ids, note -> messaging.forwardMany(messageIds, ids, note); sent = true },
        onDone = { onDone(sent) },
    )
}

/**
 * The people picker behind sharing and forwarding: recent chats and people you follow, search,
 * multi-select, and a bottom bar pinned to the visible bottom of the sheet. [send] gets the chosen
 * conversations (DMs are opened on the way for people you haven't talked to) and the note.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleSheet(
    title: String,
    link: String?,
    send: suspend (conversationIds: List<Long>, note: String?) -> Unit,
    onDone: () -> Unit,
) {
    val messaging: MessagingRepository = koinInject()
    val profiles: ProfileRepository = koinInject()
    val search: SearchRepository = koinInject()
    val me = LocalCurrentUserId.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState()
    val density = LocalDensity.current

    var recents by remember { mutableStateOf<List<ShareTarget>>(emptyList()) }
    var following by remember { mutableStateOf<List<ShareTarget>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ShareTarget>?>(null) }
    var selected by remember { mutableStateOf<Map<String, ShareTarget>>(emptyMap()) }
    var caption by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var linkCopied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        recents = runCatching { messaging.conversations().items }.getOrDefault(emptyList())
            .filter { it.accepted }
            .map { c ->
                val other = c.otherUser
                if (!c.isGroup && other != null) {
                    ShareTarget("u${other.id}", c.title, other.username, other.profilePicture, other.id, c.id, c.colors())
                } else {
                    ShareTarget("c${c.id}", c.title, null, c.picture, conversationId = c.id, colors = c.colors())
                }
            }
        loading = false
        if (me != null) {
            val out = mutableListOf<ShareTarget>()
            var cursor: Long? = null
            for (i in 0 until FOLLOWING_PAGES) {
                val page = runCatching { profiles.following(me, cursor) }.getOrNull() ?: break
                out += page.items.map { u -> ShareTarget("u${u.id}", u.displayName?.takeIf { it.isNotBlank() } ?: u.username, u.username, u.profilePicture, u.id) }
                following = out.toList()
                cursor = page.nextCursor ?: break
            }
        }
    }

    // People you follow who match come first, then everyone else the search finds.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { searchResults = null; return@LaunchedEffect }
        delay(250)
        val known = (recents + following).distinctBy { it.key }
        val followed = known.filter { t ->
            t.userId != null && following.any { it.key == t.key } && t.matches(q)
        }
        val others = known.filter { t -> t !in followed && t.matches(q) }
        searchResults = followed + others
        val remote = runCatching { search.searchUsers(q).items }.getOrDefault(emptyList())
            .filter { it.id != me }
            .map { u -> ShareTarget("u${u.id}", u.displayName?.takeIf { it.isNotBlank() } ?: u.username, u.username, u.profilePicture, u.id) }
        val seen = (followed + others).map { it.key }.toSet()
        searchResults = followed + others + remote.filter { it.key !in seen }
    }

    val shown = searchResults ?: (recents + following).distinctBy { it.key }

    fun toggle(t: ShareTarget) {
        selected = when {
            t.key in selected -> selected - t.key
            selected.size >= MAX_TARGETS -> selected
            else -> selected + (t.key to t)
        }
        error = null
    }

    fun send() {
        if (selected.isEmpty() || sending) return
        sending = true
        scope.launch {
            runCatching {
                val ids = selected.values.map { t -> t.conversationId ?: messaging.startDm(t.userId!!).id }
                send(ids, caption.trim().ifBlank { null })
            }.onSuccess { onDone() }.onFailure { e ->
                error = (e as? app.musicrant.core.network.ApiException)?.message ?: "Couldn't send. Try again."
                sending = false
            }
        }
    }

    // Where the visible bottom of the sheet is. The sheet's top moves as it's dragged between
    // half and full height; the bar rides the visible bottom instead of the sheet's real one.
    var rootHeight by remember { mutableIntStateOf(0) }
    var boxHeight by remember { mutableIntStateOf(0) }
    var boxOffsetInSheet by remember { mutableIntStateOf(0) }
    var barHeight by remember { mutableIntStateOf(0) }
    val navInsets = WindowInsets.navigationBars
    val imeInsets = WindowInsets.ime
    // Top of the content box in screen px right now: the sheet's live offset plus the fixed
    // distance from the sheet's top edge to the box (the drag handle).
    fun boxTop(): Int = runCatching { sheetState.requireOffset() }.getOrDefault(0f).toInt() + boxOffsetInSheet
    fun visibleBottom(d: androidx.compose.ui.unit.Density): Int =
        rootHeight - maxOf(navInsets.getBottom(d), imeInsets.getBottom(d))

    ModalBottomSheet(
        onDismissRequest = onDone,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f)
                .onSizeChanged { boxHeight = it.height }
                .onGloballyPositioned {
                    rootHeight = it.findRootCoordinates().size.height.toInt()
                    val sheetTop = runCatching { sheetState.requireOffset() }.getOrDefault(0f).toInt()
                    boxOffsetInSheet = it.positionInRoot().y.toInt() - sheetTop
                },
        ) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
                CompactTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search people") },
                    leadingIcon = { AppIcon(AppIcons.Search, size = 20.dp) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        AppIcon(AppIcons.Close, size = 18.dp, modifier = Modifier.clickable { query = "" })
                    }) else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                        shown.isEmpty() -> Text(
                            if (query.isBlank()) "Follow people to share with them here." else "No one matches \"${query.trim()}\".",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
                        )
                        else -> {
                            // Leave room under the last row for the bar and for the part of the
                            // sheet that's below the screen at half height.
                            val hiddenPx = (boxTop() + boxHeight - visibleBottom(density)).coerceAtLeast(0)
                            val bottomPad = with(density) { (barHeight + hiddenPx).toDp() } + 12.dp
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = bottomPad),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(shown, key = { it.key }) { t ->
                                    TargetTile(t, t.key in selected) { toggle(t) }
                                }
                            }
                        }
                    }
                }
            }

            // The bar: Copy link / Share via with nobody picked, message + Send once someone is.
            Column(
                Modifier.fillMaxWidth()
                    .offset {
                        val y = visibleBottom(this) - boxTop() - barHeight
                        IntOffset(0, y.coerceIn(0, (boxHeight - barHeight).coerceAtLeast(0)))
                    }
                    .onSizeChanged { barHeight = it.height }
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                if (selected.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (link != null) {
                            ExternalAction(
                                icon = if (linkCopied) AppIcons.Check else AppIcons.Link,
                                label = if (linkCopied) "Copied" else "Copy link",
                                modifier = Modifier.weight(1f),
                            ) { clipboard.setText(AnnotatedString(link)); linkCopied = true }
                            ExternalAction(AppIcons.ShareOut, "Share via…", Modifier.weight(1f)) { shareExternally(link) }
                        } else {
                            Text(
                                "Pick people to send this to.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        CompactTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            placeholder = { Text("Write a message…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = ::send,
                            enabled = !sending,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                when {
                                    sending -> "Sending…"
                                    selected.size == 1 -> "Send"
                                    else -> "Send separately (${selected.size})"
                                },
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ShareTarget.matches(q: String): Boolean =
    name.contains(q, ignoreCase = true) || (handle?.contains(q.removePrefix("@"), ignoreCase = true) == true)

@Composable
private fun TargetTile(t: ShareTarget, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            val ring = if (selected) Modifier.border(BorderStroke(3.dp, accent), CircleShape).padding(5.dp) else Modifier.padding(5.dp)
            Box(ring) { TargetAvatar(t, 64.dp) }
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(accent)
                        .border(BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLow), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { AppIcon(AppIcons.Check, size = 15.dp, tint = MaterialTheme.colorScheme.onPrimary) }
            }
        }
        Text(
            t.name,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        t.handle?.let {
            Text(
                "@$it",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TargetAvatar(t: ShareTarget, diameter: androidx.compose.ui.unit.Dp) {
    // No user id = a group conversation.
    UserPicture(t.picture, Modifier.size(diameter), contentDescription = t.name, group = t.userId == null)
}

@Composable
private fun ExternalAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = modifier,
    ) {
        AppIcon(icon, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
        Text(label, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 8.dp))
    }
}
