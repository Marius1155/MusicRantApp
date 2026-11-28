package app.musicrant.feature.messaging

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.CompactTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.musicrant.data.emoji.EmojiCatalog
import app.musicrant.data.messaging.DEFAULT_QUICK_REACTIONS
import app.musicrant.data.messaging.QUICK_REACTIONS_MAX
import app.musicrant.data.messaging.ReactionOut
import app.musicrant.data.messaging.UserMini
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

/**
 * The quick-reaction row at the top of a message's long-press menu: the user's own emojis, large
 * enough to hit, the one they already reacted with ringed, and an edit button at the end.
 */
@Composable
internal fun QuickReactionBar(
    emojis: List<String>,
    mine: String?,
    onPick: (String) -> Unit,
    onMore: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        emojis.forEach { e ->
            val selected = e == mine
            Box(
                Modifier.size(46.dp).clip(CircleShape)
                    .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)) else Modifier)
                    .clickable { onPick(e) },
                contentAlignment = Alignment.Center,
            ) { Text(e, fontSize = 28.sp) }
        }
        // Any emoji, just this once (the bar itself doesn't change).
        BarButton(AppIcons.Add, onMore)
        BarButton(AppIcons.Edit, onEdit)
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 2.dp).size(38.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** Who reacted with what: tabs per emoji, one row per person; your own row removes yours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReactorsSheet(
    reactions: List<ReactionOut>,
    currentUserId: Long,
    userFor: (Long) -> UserMini?,
    onRemoveMine: () -> Unit,
    onDismiss: () -> Unit,
) {
    val byEmoji = reactions.groupBy { it.emoji }
    var filter by remember { mutableStateOf<String?>(null) }
    val shown = filter?.let { byEmoji[it].orEmpty() } ?: reactions
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "Reactions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterPill("All ${reactions.size}", filter == null) { filter = null }
                byEmoji.forEach { (emoji, list) -> FilterPill("$emoji ${list.size}", filter == emoji) { filter = emoji } }
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(shown, key = { "${it.userId}-${it.emoji}" }) { r ->
                    val user = userFor(r.userId)
                    val isMe = r.userId == currentUserId
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (isMe) Modifier.clickable { onRemoveMine(); onDismiss() } else Modifier)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        UserPicture(user?.profilePicture, Modifier.size(44.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isMe) "You" else user?.displayName?.takeIf { it.isNotBlank() } ?: user?.username ?: "Someone",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isMe) "Tap to remove" else user?.username?.let { "@$it" }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Text(r.emoji, fontSize = 26.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/**
 * Customize the quick-reaction bar: tap a slot, then any emoji to put there (the selection then
 * moves to the next slot). The first slot is the double-tap reaction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditQuickReactionsSheet(
    current: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var slots by remember { mutableStateOf(current) }
    var selected by remember { mutableIntStateOf(0) }
    fun put(e: String) {
        val next = slots.toMutableList()
        // Already on the bar elsewhere: swap it here instead of showing it twice.
        val existing = next.indexOf(e)
        if (selected >= next.size) {
            if (existing >= 0) return
            next += e
        } else {
            if (existing >= 0 && existing != selected) next[existing] = next[selected]
            next[selected] = e
        }
        slots = next
        selected = (selected + 1).coerceAtMost(minOf(next.size, QUICK_REACTIONS_MAX - 1))
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Quick reactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { slots = DEFAULT_QUICK_REACTIONS; selected = 0 }) { Text("Reset") }
            }
            Text(
                "Tap a slot, then pick its emoji. The first one is your double-tap reaction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slots.forEachIndexed { i, e ->
                    Slot(selected == i, onClick = { selected = i }) { Text(e, fontSize = 28.sp) }
                }
                if (slots.size < QUICK_REACTIONS_MAX) {
                    Slot(selected >= slots.size, onClick = { selected = slots.size }) {
                        AppIcon(AppIcons.Add, size = 22.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (slots.size > 1 && selected < slots.size) {
                    TextButton(onClick = {
                        slots = slots.filterIndexed { i, _ -> i != selected }
                        selected = selected.coerceAtMost(slots.size - 1)
                    }) { Text("Remove") }
                }
            }
            EmojiPicker(onPick = ::put, modifier = Modifier.weight(1f))
            Button(
                onClick = { onSave(slots); onDismiss() },
                enabled = slots.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Slot(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .then(if (selected) Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Search plus a tab per category over the whole emoji catalog. */
@Composable
internal fun EmojiPicker(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    val groups = EmojiCatalog.groups
    val grid = if (query.isBlank()) groups[tab].emojis else EmojiCatalog.search(query)
    Column(modifier) {
        CompactTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search emoji") },
            leadingIcon = { AppIcon(AppIcons.Search, size = 20.dp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        if (query.isBlank()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                groups.forEachIndexed { i, g ->
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                            .then(if (i == tab) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)) else Modifier)
                            .clickable { tab = i },
                        contentAlignment = Alignment.Center,
                    ) { Text(g.icon, fontSize = 20.sp) }
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(46.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            items(grid, key = { it.char }) { e ->
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).clickable { onPick(e.char) },
                    contentAlignment = Alignment.Center,
                ) { Text(e.char, fontSize = 28.sp) }
            }
        }
    }
}

/** React once with any emoji, found by browsing or by name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReactWithAnySheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f).navigationBarsPadding().imePadding()) {
            Text(
                "React with",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
            )
            EmojiPicker(onPick = { onPick(it); onDismiss() }, modifier = Modifier.weight(1f))
        }
    }
}
