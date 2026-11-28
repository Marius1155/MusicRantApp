package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.admin.AdminUser
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

private val FILTERS = listOf(
    UserFilter.ALL to "All",
    UserFilter.SUSPENDED to "Suspended",
    UserFilter.COMPED to "Free premium",
)

/**
 * Find an account and act on it. The row itself carries the two things staff scan for - whether
 * the account is in trouble, and whether its premium is paid for or given away.
 */
@Composable
fun UserAdminScreen(
    viewModel: UserAdminViewModel,
    isSuperuser: Boolean,
    onBack: () -> Unit,
    onOpenProfile: (Long) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader("Users", onBack)

            OutlinedTextField(
                value = ui.query,
                onValueChange = viewModel::setQuery,
                label = { Text("Username or email (start of), or id") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                leadingIcon = { AppIcon(AppIcons.Search, size = 18.dp) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            SegmentedPills(
                options = FILTERS.map { it.second },
                selectedIndex = FILTERS.indexOfFirst { it.first == ui.filter }.coerceAtLeast(0),
                onSelect = { viewModel.setFilter(FILTERS[it].first) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            ui.error.takeIf { ui.selected == null }?.let {
                AdminBanner(it, isError = true, onDismiss = viewModel::clearMessages)
            }

            when {
                ui.loading && ui.results.isEmpty() -> AdminLoading()
                ui.results.isEmpty() -> AdminEmpty("No accounts match that.")
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(ui.results, key = { it.id }) { user ->
                        UserRow(user) { viewModel.select(user) }
                    }
                }
            }
        }
    }

    ui.selected?.let { user ->
        UserActionSheet(
            user = user,
            history = ui.history,
            working = ui.working,
            message = ui.message,
            error = ui.error,
            isSuperuser = isSuperuser,
            onDismiss = viewModel::dismiss,
            onOpenProfile = { onOpenProfile(user.id) },
            onSuspend = { duration, reason -> viewModel.suspend(user.id, duration, reason) },
            onUnsuspend = { viewModel.unsuspend(user.id) },
            onClose = { reason -> viewModel.close(user.id, reason) },
            onReopen = { viewModel.reopen(user.id) },
            onGrantComp = { tier, lifetime, expiresAt, reason ->
                viewModel.grantComp(user.id, tier, lifetime, expiresAt, reason)
            },
            onRevokeComp = { viewModel.revokeComp(user.id) },
            onSetRole = { role -> viewModel.setRole(user.id, role) },
        )
    }
}

@Composable
private fun UserRow(user: AdminUser, onClick: () -> Unit) {
    AdminCard(Modifier.clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                if (user.profilePicture != null) {
                    AsyncImage(
                        model = user.profilePicture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    AppIcon(AppIcons.Person, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (user.isStaff) {
                        AppIcon(AppIcons.Shield, size = 14.dp, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    "@${user.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (user.subscriptionTier != Tiers.FREE) {
                        StatusPill(Tiers.label(user.subscriptionTier), MaterialTheme.colorScheme.primary)
                    }
                    PremiumSourcePill(user)
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (user.isSuspended) StatusPill("Suspended", MaterialTheme.colorScheme.error)
                if (user.isClosed) StatusPill("Closed", MaterialTheme.colorScheme.error)
            }
        }
    }
}
