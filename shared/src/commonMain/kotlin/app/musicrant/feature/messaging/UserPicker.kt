package app.musicrant.feature.messaging

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.CompactTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.search.SearchRepository
import app.musicrant.ui.components.LocalCurrentUserId
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** A person in a picker list. */
data class PickUser(val id: Long, val name: String, val username: String, val picture: String?)

private const val FOLLOWING_PAGES = 5

/**
 * Pick several people: selected ones sit as chips on top; below, people you follow and, when
 * searching, followed matches first and then everyone else the search finds. [exclude] hides
 * people already in (e.g. current group members).
 */
@Composable
fun UserMultiPicker(
    selected: List<PickUser>,
    onToggle: (PickUser) -> Unit,
    modifier: Modifier = Modifier,
    exclude: Set<Long> = emptySet(),
    maxSelected: Int = Int.MAX_VALUE,
) {
    val profiles: ProfileRepository = koinInject()
    val search: SearchRepository = koinInject()
    val me = LocalCurrentUserId.current
    var following by remember { mutableStateOf<List<PickUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PickUser>?>(null) }

    LaunchedEffect(me) {
        if (me == null) { loading = false; return@LaunchedEffect }
        val out = mutableListOf<PickUser>()
        var cursor: Long? = null
        for (i in 0 until FOLLOWING_PAGES) {
            val page = runCatching { profiles.following(me, cursor) }.getOrNull() ?: break
            out += page.items.map { PickUser(it.id, it.displayName?.takeIf { n -> n.isNotBlank() } ?: it.username, it.username, it.profilePicture) }
            following = out.toList()
            loading = false
            cursor = page.nextCursor ?: break
        }
        loading = false
    }

    LaunchedEffect(query) {
        val q = query.trim().removePrefix("@")
        if (q.isEmpty()) { results = null; return@LaunchedEffect }
        delay(250)
        val followed = following.filter { it.name.contains(q, true) || it.username.contains(q, true) }
        results = followed
        val remote = runCatching { search.searchUsers(q).items }.getOrDefault(emptyList())
            .filter { it.id != me }
            .map { PickUser(it.id, it.displayName?.takeIf { n -> n.isNotBlank() } ?: it.username, it.username, it.profilePicture) }
        val seen = followed.map { it.id }.toSet()
        results = followed + remote.filter { it.id !in seen }
    }

    val shown = (results ?: following).filter { it.id !in exclude && it.id != me }
    val selectedIds = selected.map { it.id }.toSet()

    Column(modifier) {
        if (selected.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                selected.forEach { u ->
                    Row(
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .clickable { onToggle(u) }
                            .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PickAvatar(u, 26.dp)
                        Text(u.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        AppIcon(AppIcons.Close, size = 14.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        CompactTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search people") },
            leadingIcon = { AppIcon(AppIcons.Search, size = 20.dp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
        if (query.isBlank() && following.isNotEmpty()) {
            Text(
                "People you follow",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                loading && shown.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                shown.isEmpty() -> Text(
                    if (query.isBlank()) "Search for someone to message." else "No one matches \"${query.trim()}\".",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.TopCenter).padding(24.dp),
                )
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    items(shown, key = { it.id }) { u ->
                        val on = u.id in selectedIds
                        val canAdd = on || selected.size < maxSelected
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = canAdd) { onToggle(u) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PickAvatar(u, 48.dp)
                            Column(Modifier.weight(1f)) {
                                Text(u.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("@${u.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Box(
                                Modifier.size(24.dp).clip(CircleShape)
                                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .border(2.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (on) AppIcon(AppIcons.Check, size = 16.dp, tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PickAvatar(u: PickUser, size: Dp) {
    UserPicture(u.picture, Modifier.size(size))
}
