package app.musicrant.feature.profile

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.profile.ConnectionUser
import app.musicrant.ui.components.PagedColumn
import coil3.compose.AsyncImage

@Composable
fun ConnectionsScreen(
    viewModel: ConnectionsViewModel,
    onBack: () -> Unit,
    onOpenProfile: (Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.Back) }
            Text(viewModel.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            ui.items.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(ui.error ?: "Nobody here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> PagedColumn(
                loadingMore = ui.loadingMore,
                hasMore = ui.nextCursor != null,
                onLoadMore = viewModel::loadMore,
            ) {
                items(ui.items, key = { it.id }) { user ->
                    ConnectionRow(
                        user = user,
                        busy = user.id in ui.busy,
                        onOpenProfile = { onOpenProfile(user.id) },
                        onToggleFollow = { viewModel.toggleFollow(user.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionRow(
    user: ConnectionUser,
    busy: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpenProfile).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserPicture(user.profilePicture, Modifier.size(44.dp), contentDescription = user.username)
        Column(Modifier.weight(1f)) {
            Text(user.displayName?.takeIf { it.isNotBlank() } ?: user.username, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text("@${user.username}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        if (user.isFollowing) {
            OutlinedButton(onClick = onToggleFollow, enabled = !busy) { Text("Following") }
        } else {
            Button(onClick = onToggleFollow, enabled = !busy) { Text("Follow") }
        }
    }
}
