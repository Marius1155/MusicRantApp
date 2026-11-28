package app.musicrant.feature.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.musicrant.data.auth.UserResponse
import app.musicrant.data.catalog.CardData
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.feed.FeedViewModel
import app.musicrant.feature.messaging.ConversationsScreen
import app.musicrant.feature.messaging.ConversationsViewModel
import app.musicrant.feature.feed.FollowingFeedViewModel
import app.musicrant.feature.feed.HomeFeedScreen
import app.musicrant.feature.notifications.NotificationsScreen
import app.musicrant.feature.notifications.NotificationsViewModel
import app.musicrant.feature.profile.ProfileScreen
import app.musicrant.feature.profile.ProfileViewModel
import app.musicrant.feature.search.SearchScreen
import app.musicrant.ui.theme.AppIcons
import app.musicrant.feature.search.SearchViewModel
import app.musicrant.ui.theme.ThemeController

// Monochrome via the U+FE0E "text presentation" selector (Material Icons aren't published for
// this Compose version). Swap these for bundled vector assets when the design is finalized.
internal enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("Home", AppIcons.Home),
    SEARCH("Search", AppIcons.Search),
    NOTIFICATIONS("Activity", AppIcons.Notifications),
    MESSAGES("Messages", AppIcons.Mail),
    PROFILE("Profile", AppIcons.Person),
}

@Composable
fun TabsScreen(
    // Owned by MainNavigator (one back stack per tab).
    selectedTabIndex: Int,
    // Bumped per tab when it's re-tapped at its root; keys that tab's content.
    reselectKey: Int,
    searchViewModel: SearchViewModel,
    feedViewModel: FeedViewModel,
    followingFeedViewModel: FollowingFeedViewModel,
    notificationsViewModel: NotificationsViewModel,
    actions: PostActions,
    user: UserResponse,
    themeController: ThemeController,
    profileRepo: ProfileRepository,
    messagingRepo: MessagingRepository,
    messagingSocket: MessagingSocket,
    profileReloadKey: Int,
    onOpenCard: (CardData) -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenConnections: (Long, Boolean) -> Unit,
    onEditProfile: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    onNewMessage: () -> Unit,
    onShare: (String, Long) -> Unit,
    onCompose: () -> Unit,
    onAddCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
    onCustomizeProfile: () -> Unit = {},
    onEditFavorites: () -> Unit = {},
    onOpenContributors: () -> Unit = {},
    onLogout: () -> Unit,
) {
    val tab = Tab.entries.getOrElse(selectedTabIndex) { Tab.HOME }

    // The bottom bar itself lives in MainScreen (MainTabBar) so it stays up on pushed screens.
    Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
          key(tab, reselectKey) {
            when (tab) {
                Tab.HOME -> HomeFeedScreen(
                    forYouViewModel = feedViewModel,
                    followingViewModel = followingFeedViewModel,
                    actions = actions,
                    onOpenThread = onOpenThread,
                    onOpenObject = onOpenObject,
                    onOpenProfile = onOpenProfile,
                    onShare = onShare,
                    onCompose = onCompose,
                )
                Tab.SEARCH -> SearchScreen(
                    viewModel = searchViewModel,
                    onOpenCard = onOpenCard,
                    onOpenProfile = onOpenProfile,
                    onOpenThread = onOpenThread,
                    actions = actions,
                    onOpenObject = onOpenObject,
                    onShare = onShare,
                    userTier = user.subscriptionTier,
                    onAddCatalog = onAddCatalog,
                )
                Tab.NOTIFICATIONS -> NotificationsScreen(viewModel = notificationsViewModel, onOpenThread = onOpenThread, onOpenProfile = onOpenProfile, onOpenContributors = onOpenContributors)
                Tab.MESSAGES -> {
                    val convVm = viewModel(key = "conversations") { ConversationsViewModel(messagingRepo, messagingSocket, profileRepo, actions, user.id) }
                    ConversationsScreen(
                        viewModel = convVm,
                        currentUserId = user.id,
                        onOpenConversation = onOpenConversation,
                        onNewMessage = onNewMessage,
                    )
                }
                Tab.PROFILE -> {
                    val profileVm = viewModel(key = "profile-tab-${user.id}") { ProfileViewModel(profileRepo, user.id) }
                    LaunchedEffect(profileReloadKey) { if (profileReloadKey > 0) profileVm.load() }
                    // Each visit to the tab refreshes it quietly.
                    LaunchedEffect(Unit) { if (profileVm.ui.value.profile != null) profileVm.refresh() }
                    ProfileScreen(
                        viewModel = profileVm,
                        actions = actions,
                        onBack = null,
                        onOpenThread = onOpenThread,
                        onOpenObject = onOpenObject,
                        onOpenProfile = onOpenProfile,
                        onOpenConnections = onOpenConnections,
                        onEditProfile = onEditProfile,
                        onShare = onShare,
                        onOpenSettings = onOpenSettings,
                        onCustomize = onCustomizeProfile,
                        onEditFavorites = onEditFavorites,
                    )
                }
            }
          }
        }
    }
}

/**
 * The app-wide bottom bar. Tapping another tab shows its stack as it was left; re-tapping the
 * selected one pops it to its root, or (already there) remounts the root to scroll it to top.
 */
@Composable
fun MainTabBar(selectedTabIndex: Int, onTap: (Int) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Tab.entries.forEachIndexed { index, entry ->
            NavigationBarItem(
                selected = selectedTabIndex == index,
                onClick = { onTap(index) },
                icon = { androidx.compose.material3.Icon(entry.icon, contentDescription = entry.label) },
                label = { Text(entry.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

internal const val SEARCH_TAB = 1

@Composable
private fun Placeholder(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
