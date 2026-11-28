package app.musicrant.feature.main

import app.musicrant.data.catalog.cardImage
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.ui.components.LocalCurrentUserId
import app.musicrant.ui.components.LocalCurrentUserTier
import app.musicrant.ui.components.LocalDeletePost
import app.musicrant.ui.components.LocalEditPost
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.musicrant.core.platform.PlatformBackHandler
import app.musicrant.core.push.PushNavigation
import app.musicrant.core.push.PushTarget
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.auth.UserResponse
import app.musicrant.data.admin.AdminRepository
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.cover.CoverRepository
import app.musicrant.data.video.VideoRepository
import app.musicrant.feature.admin.AdminHomeScreen
import app.musicrant.feature.admin.AdminHomeViewModel
import app.musicrant.feature.admin.AuditLogScreen
import app.musicrant.feature.admin.AuditLogViewModel
import app.musicrant.feature.admin.CoverQueueScreen
import app.musicrant.feature.admin.CoverQueueViewModel
import app.musicrant.feature.admin.ReportQueueScreen
import app.musicrant.feature.admin.ReportQueueViewModel
import app.musicrant.feature.admin.UserActionSheet
import app.musicrant.feature.admin.UserAdminScreen
import app.musicrant.feature.admin.UserAdminViewModel
import app.musicrant.feature.catalog.AddCatalogScreen
import app.musicrant.feature.catalog.AddCatalogViewModel
import app.musicrant.feature.cover.AddCoverScreen
import app.musicrant.feature.cover.AddCoverViewModel
import app.musicrant.data.feed.FeedRepository
import app.musicrant.data.notification.NotificationRepository
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.search.SearchRepository
import app.musicrant.feature.compose.PostComposerScreen
import app.musicrant.feature.compose.PostComposerViewModel
import app.musicrant.feature.catalog.CatalogListScreen
import app.musicrant.feature.catalog.GenreScreen
import app.musicrant.feature.catalog.GenreViewModel
import app.musicrant.feature.catalog.CatalogListViewModel
import app.musicrant.feature.detail.DetailScreen
import app.musicrant.feature.detail.DetailViewModel
import app.musicrant.feature.feed.FeedViewModel
import app.musicrant.feature.feed.FollowingFeedViewModel
import app.musicrant.data.catalog.Colors12
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.messaging.ChatScreen
import app.musicrant.feature.messaging.ChatViewModel
import app.musicrant.feature.messaging.GroupInfoScreen
import app.musicrant.feature.messaging.GroupInfoViewModel
import app.musicrant.feature.messaging.NewMessageScreen
import app.musicrant.feature.messaging.NewMessageViewModel
import app.musicrant.feature.messaging.ShareSheet
import app.musicrant.core.links.DeepLinks
import app.musicrant.core.push.BannerTarget
import app.musicrant.feature.notifications.NotificationsViewModel
import app.musicrant.feature.profile.ColorThemeScreen
import app.musicrant.feature.profile.ColorThemeViewModel
import app.musicrant.feature.profile.ConnectionsScreen
import app.musicrant.feature.profile.ConnectionsViewModel
import app.musicrant.feature.profile.EditProfileScreen
import app.musicrant.feature.profile.EditProfileViewModel
import app.musicrant.feature.profile.ProfileScreen
import app.musicrant.feature.profile.SettingsScreen
import app.musicrant.feature.profile.SettingsViewModel
import app.musicrant.feature.profile.ProfileViewModel
import app.musicrant.feature.reviews.ObjectReviewsScreen
import app.musicrant.feature.reviews.ObjectReviewsViewModel
import app.musicrant.feature.reviews.ReviewComposerScreen
import app.musicrant.feature.reviews.ReviewComposerViewModel
import app.musicrant.feature.search.SearchViewModel
import app.musicrant.feature.thread.ThreadScreen
import app.musicrant.feature.thread.ThreadViewModel
import app.musicrant.ui.theme.ThemeController
import org.koin.compose.koinInject

@Composable
fun MainScreen(user: UserResponse, onLogout: () -> Unit) {
    val searchRepo: SearchRepository = koinInject()
    val draftStore: app.musicrant.data.profile.DesignDraftStore = koinInject()
    val catalogRepo: CatalogRepository = koinInject()
    val reviewRepo: ReviewRepository = koinInject()
    val feedRepo: FeedRepository = koinInject()
    val notifRepo: NotificationRepository = koinInject()
    val profileRepo: ProfileRepository = koinInject()
    val messagingRepo: MessagingRepository = koinInject()
    val messagingSocket: MessagingSocket = koinInject()

    // The sender's own picture palette colours their chat bubbles; loaded once per session
    // rather than per conversation.
    var myColors by remember(user.id) { mutableStateOf<Colors12?>(null) }
    LaunchedEffect(user.id) {
        // The public profile carries the resolved palette, i.e. the custom one when the
        // user has set it and the picture's otherwise - the same precedence the rest of
        // the app shows them by.
        myColors = runCatching { profileRepo.profile(user.id) }.getOrNull()?.colors
    }
    val s3Uploader: S3Uploader = koinInject()
    val videoProcessing: app.musicrant.data.media.VideoProcessing = koinInject()
    val postUploader: app.musicrant.feature.compose.PostUploader = koinInject()
    // You, as the author of the "Posting…" copies of what you post.
    val me = app.musicrant.data.review.PostAuthor(
        id = user.id, username = user.username, displayName = user.displayName, subscriptionTier = user.subscriptionTier,
    )
    val themeController: ThemeController = koinInject()
    val authRepo: AuthRepository = koinInject()
    val videoRepo: VideoRepository = koinInject()
    val coverRepo: CoverRepository = koinInject()
    val adminRepo: AdminRepository = koinInject()

    val isStaff = user.role == "admin" || user.role == "superuser"

    val nav = rememberMainNavigator()
    val scope = rememberCoroutineScope()
    val actions = remember { PostActions(reviewRepo, scope) }

    val selectedTab = nav.selectedTab
    // Per tab, bumped by a re-tap at its root: remounts it (lists back to top).
    val reselectKeys = remember { mutableStateListOf(0, 0, 0, 0, 0) }

    // Hardware / gesture back (Android, and predictive-back) maps to the in-app stack instead of
    // finishing the activity; at another tab's root it goes Home first. iOS uses the
    // SwipeBackHost edge gesture below.
    PlatformBackHandler(enabled = nav.canGoBack || nav.selectedTab != 0) {
        if (nav.canGoBack) nav.back() else nav.selectTab(0)
    }

    // Bumped after a write (new post, profile edit) so cached screens refetch instead of
    // showing stale local state.
    var profileReloadKey by remember { mutableStateOf(0) }

    val searchVm = viewModel { SearchViewModel(searchRepo, catalogRepo) }
    val feedVm = viewModel { FeedViewModel(feedRepo) }
    val followingFeedVm = viewModel { FollowingFeedViewModel(feedRepo) }
    val notifVm = viewModel { NotificationsViewModel(notifRepo) }

    val onTabTap: (Int) -> Unit = { index ->
        when {
            index != selectedTab -> nav.selectTab(index)
            nav.canGoBack -> nav.resetToRoot()
            else -> {
                reselectKeys[index] = reselectKeys[index] + 1
                if (index == SEARCH_TAB) searchVm.clearQuery()
            }
        }
    }

    fun openDetail(contentType: String, id: Long, title: String = "") {
        nav.push(MainDestination.Detail(contentType, id, title))
    }

    val onOpenCard: (CardData) -> Unit = { card ->
        searchVm.recordObjectTap(card)
        nav.push(MainDestination.Detail(card.contentType, card.id, card.title))
    }
    val onOpenGenre: (Long, String) -> Unit = { id, title -> nav.push(MainDestination.Genre(id, title)) }
    val onOpenReviews: (String, Long, String) -> Unit = { ct, id, title -> nav.push(MainDestination.Reviews(ct, id, title)) }
    val onWriteReview: (String, Long, String) -> Unit = { ct, id, title -> nav.push(MainDestination.ReviewComposer(ct, id, title)) }
    val onOpenThread: (Long) -> Unit = { id -> nav.push(MainDestination.Thread(id)) }
    val onOpenObject: (String, Long) -> Unit = { ct, id -> openDetail(ct, id) }
    val onCompose: () -> Unit = { nav.push(MainDestination.PostComposer) }
    val onOpenProfile: (Long) -> Unit = { id -> nav.push(MainDestination.Profile(id)) }
    val onTierChanged: () -> Unit = { scope.launch { authRepo.refreshUser() } }
    var shareTarget by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val onShare: (String, Long) -> Unit = { ct, id -> shareTarget = ct to id }
    val onOpenConversation: (Long) -> Unit = { id -> nav.push(MainDestination.Chat(id)) }
    // Why a chat couldn't be opened (blocked, or today's message-request limit); it failed silently before.
    var dmError by remember { mutableStateOf<String?>(null) }
    val onMessageUser: (Long) -> Unit = { uid ->
        scope.launch {
            runCatching { messagingRepo.startDm(uid) }
                .onSuccess { nav.push(MainDestination.Chat(it.id)) }
                .onFailure { e -> dmError = (e as? app.musicrant.core.network.ApiException)?.message ?: "Couldn't open that conversation." }
        }
    }

    // A shared link that opened the app: posts open their thread, everything else its page.
    val linkTarget by DeepLinks.pending.collectAsState()
    LaunchedEffect(linkTarget) {
        val t = linkTarget ?: return@LaunchedEffect
        if (t.contentType == "reviews") nav.push(MainDestination.Thread(t.id)) else openDetail(t.contentType, t.id)
        DeepLinks.consume()
    }

    // Route a tapped push notification (set by platform code) to its destination.
    val pushTarget by PushNavigation.pending.collectAsState()
    LaunchedEffect(pushTarget) {
        when (val t = pushTarget) {
            is PushTarget.Conversation -> { nav.resetToRoot(); nav.push(MainDestination.Chat(t.id)) }
            PushTarget.Activity -> { nav.selectTab(2); nav.resetToRoot() }
            null -> {}
        }
        if (pushTarget != null) PushNavigation.consume()
    }

    CompositionLocalProvider(
        LocalCurrentUserId provides user.id,
        LocalCurrentUserTier provides user.subscriptionTier,
        LocalDeletePost provides actions::delete,
        LocalEditPost provides { post -> nav.push(MainDestination.EditPost(post)) },
    ) {
    Box(Modifier.fillMaxSize()) {
    // Like big apps, the tab bar stays under every screen except a conversation (and what's
    // opened from it) and the post / review composers. It also steps aside for the keyboard, so a screen's imePadding lines
    // its input up with the keyboard rather than with the bar.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showTabBar = !nav.hidesTabBar && !imeVisible
    Column(Modifier.fillMaxSize()) {
    Box(
        Modifier.weight(1f).fillMaxWidth()
            // The bar already pads for the system navigation bar; screens above it mustn't again.
            .then(if (showTabBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
    ) {
    SwipeBackHost(current = nav.current, below = nav.below, onBack = nav::back) { dest ->
        nav.EntryScope(dest) {
        when (dest) {
            MainDestination.Tabs -> TabsScreen(
                selectedTabIndex = selectedTab,
                reselectKey = reselectKeys[selectedTab],
                searchViewModel = searchVm,
                feedViewModel = feedVm,
                followingFeedViewModel = followingFeedVm,
                notificationsViewModel = notifVm,
                actions = actions,
                user = user,
                themeController = themeController,
                profileRepo = profileRepo,
                messagingRepo = messagingRepo,
                messagingSocket = messagingSocket,
                profileReloadKey = profileReloadKey,
                onOpenCard = onOpenCard,
                onOpenThread = onOpenThread,
                onOpenObject = onOpenObject,
                onOpenProfile = onOpenProfile,
                onOpenConnections = { uid, followers -> nav.push(MainDestination.Connections(uid, followers)) },
                onEditProfile = { nav.push(MainDestination.EditProfile(user.id)) },
                onOpenConversation = onOpenConversation,
                onNewMessage = { nav.push(MainDestination.NewMessage) },
                onShare = onShare,
                onCompose = onCompose,
                onAddCatalog = { nav.push(MainDestination.AddCatalog) },
                onOpenSettings = { nav.push(MainDestination.Settings) },
                onCustomizeProfile = { nav.push(MainDestination.ProfileStudio) },
                onEditFavorites = { nav.push(MainDestination.EditFavorites) },
                onOpenContributors = { nav.push(MainDestination.AdminContributors) },
                onLogout = onLogout,
            )

            is MainDestination.Detail -> {
                val vm = viewModel(key = "detail-${dest.contentType}-${dest.id}") {
                    DetailViewModel(catalogRepo, dest.contentType, dest.id, reviewRepo)
                }
                // Give this item's entry in Search's recents its picture, now that it's known.
                val detailState by vm.state.collectAsStateWithLifecycle()
                LaunchedEffect(detailState) {
                    (detailState as? app.musicrant.feature.detail.DetailState.Loaded)?.let { loaded ->
                        val (ct, id, image) = loaded.detail.cardImage()
                        searchVm.refreshRecentImage(ct, id, image)
                    }
                }
                DetailScreen(
                    vm, nav::back, onOpenCard, onOpenReviews, onWriteReview,
                    userTier = user.subscriptionTier,
                    onAddCover = { pid, title -> nav.push(MainDestination.AddCover(pid, title)) },
                    onSeeAll = { source -> nav.push(MainDestination.CatalogList(source)) },
                    onOpenGenre = onOpenGenre,
                    onReport = actions::reportObject,
                    onShare = onShare,
                    onOpenTopicReviews = { ct, id, title, topic ->
                        nav.push(MainDestination.Reviews(ct, id, title, topic))
                    },
                    onOpenThread = onOpenThread,
                )
            }

            is MainDestination.Genre -> {
                val vm = viewModel(key = "genre-${dest.genreId}") {
                    GenreViewModel(catalogRepo, dest.genreId, dest.title)
                }
                GenreScreen(vm, nav::back, onOpenCard, onSeeAll = { source -> nav.push(MainDestination.CatalogList(source)) })
            }

            is MainDestination.CatalogList -> {
                val vm = viewModel(key = "list-${dest.source.kind}-${dest.source.id}") {
                    CatalogListViewModel(catalogRepo, dest.source)
                }
                CatalogListScreen(dest.source, vm, nav::back, onOpenCard)
            }

            is MainDestination.Reviews -> {
                val vm = viewModel(key = "reviews-${dest.contentType}-${dest.objectId}-${dest.topic}") {
                    ObjectReviewsViewModel(catalogRepo, dest.contentType, dest.objectId, dest.topic)
                }
                ObjectReviewsScreen(dest.title, dest.contentType, vm, actions, nav::back, onOpenThread, onOpenObject, onOpenProfile, onShare)
            }

            is MainDestination.ReviewComposer -> {
                val vm = viewModel(key = "composer-${dest.contentType}-${dest.objectId}") {
                    ReviewComposerViewModel(
                        reviewRepo, dest.contentType, dest.objectId, user.subscriptionTier, postUploader,
                        author = me,
                        reviewedObject = app.musicrant.data.review.OrderingObject(title = dest.title),
                    )
                }
                ReviewComposerScreen(dest.title, vm, nav::back, nav::back)
            }

            is MainDestination.Thread -> {
                val vm = viewModel(key = "thread-${dest.reviewId}") { ThreadViewModel(reviewRepo, searchRepo, s3Uploader, dest.reviewId, videoProcessing, postUploader, me) }
                ThreadScreen(vm, actions, nav::back, onOpenThread, onOpenObject, onOpenProfile, onShare)
            }

            MainDestination.PostComposer -> {
                val vm = viewModel { PostComposerViewModel(
                    reviewRepo, searchRepo, s3Uploader, user.subscriptionTier, videoProcessing, postUploader,
                    author = me,
                )  }
                PostComposerScreen(
                    vm, nav::back,
                    userId = user.id,
                    userName = user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                    userHandle = user.username,
                    onDone = {
                        // The feeds and the profile pick the new post up from SessionEvents.
                        nav.back()
                    },
                )
            }

            is MainDestination.EditPost -> {
                val vm = viewModel { PostComposerViewModel(
                    reviewRepo, searchRepo, s3Uploader, user.subscriptionTier, videoProcessing, postUploader,
                    author = me, editing = dest.post,
                )  }
                PostComposerScreen(
                    vm, nav::back,
                    userId = user.id,
                    userName = user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                    userHandle = user.username,
                    editWindowNote = "You can edit for ${if (user.subscriptionTier == app.musicrant.data.review.Tier.FREE) "5 minutes" else "an hour"} after posting.",
                    // The post updates in place wherever it's shown once the edit is saved.
                    onDone = { nav.back() },
                )
            }

            is MainDestination.Profile -> {
                val vm = viewModel(key = "profile-${dest.userId}") { ProfileViewModel(profileRepo, dest.userId) }
                LaunchedEffect(profileReloadKey) { if (profileReloadKey > 0) vm.load() }
                // A profile opened earlier this session is still in memory; bring it up to date
                // (their new picture, posts) rather than showing what it was then.
                LaunchedEffect(Unit) { if (vm.ui.value.profile != null) vm.refresh() }
                // Staff get the same account tools the admin panel has, without leaving the
                // profile they're already looking at. Same endpoints, same server checks.
                val adminVm = if (isStaff) {
                    viewModel(key = "profile-admin-${dest.userId}") {
                        UserAdminViewModel(adminRepo, autoSearch = false)
                    }
                } else null
                ProfileScreen(
                    viewModel = vm,
                    actions = actions,
                    onBack = nav::back,
                    onOpenThread = onOpenThread,
                    onOpenObject = onOpenObject,
                    onOpenProfile = onOpenProfile,
                    onOpenConnections = { uid, followers -> nav.push(MainDestination.Connections(uid, followers)) },
                    onEditProfile = { nav.push(MainDestination.EditProfile(dest.userId)) },
                    onMessage = onMessageUser,
                    onShare = onShare,
                    onManageAccount = adminVm?.let { { it.selectById(dest.userId) } },
                    onCustomize = { nav.push(MainDestination.ProfileStudio) },
                    onEditFavorites = { nav.push(MainDestination.EditFavorites) },
                )
                adminVm?.let { avm ->
                    val adminUi by avm.ui.collectAsStateWithLifecycle()
                    adminUi.selected?.let { target ->
                        UserActionSheet(
                            user = target,
                            history = adminUi.history,
                            working = adminUi.working,
                            message = adminUi.message,
                            error = adminUi.error,
                            isSuperuser = user.role == "superuser",
                            onDismiss = avm::dismiss,
                            onOpenProfile = avm::dismiss,  // already on it
                            onSuspend = { d, r -> avm.suspend(target.id, d, r) },
                            onUnsuspend = { avm.unsuspend(target.id) },
                            onClose = { r -> avm.close(target.id, r) },
                            onReopen = { avm.reopen(target.id) },
                            onGrantComp = { tier, lifetime, expiresAt, reason ->
                                avm.grantComp(target.id, tier, lifetime, expiresAt, reason)
                            },
                            onRevokeComp = { avm.revokeComp(target.id) },
                            onSetRole = { role -> avm.setRole(target.id, role) },
                        )
                    }
                }
            }

            is MainDestination.Connections -> {
                val vm = viewModel(key = "connections-${dest.userId}-${dest.showFollowers}") {
                    ConnectionsViewModel(profileRepo, dest.userId, dest.showFollowers)
                }
                ConnectionsScreen(vm, nav::back, onOpenProfile)
            }

            is MainDestination.EditProfile -> {
                val vm = viewModel(key = "edit-profile-${dest.userId}") {
                    EditProfileViewModel(profileRepo, s3Uploader, authRepo, dest.userId)
                }
                // Picture/banner uploads land outside Save, so refresh the profile on any exit.
                EditProfileScreen(
                    viewModel = vm,
                    onBack = { nav.back(); profileReloadKey++ },
                    onSaved = { nav.back(); profileReloadKey++ },
                    onEditColors = { nav.push(MainDestination.EditColors) },
                )
            }

            MainDestination.EditFavorites -> {
                val vm = viewModel(key = "favorites-editor") {
                    app.musicrant.feature.profile.favorites.FavoritesEditorViewModel(profileRepo, searchRepo, user.id)
                }
                app.musicrant.feature.profile.favorites.FavoritesEditorScreen(vm, onBack = nav::back)
            }

            MainDestination.ProfileStudio -> {
                val vm = viewModel(key = "studio") {
                    app.musicrant.feature.profile.design.ProfileStudioViewModel(profileRepo, s3Uploader, draftStore, user.id)
                }
                app.musicrant.feature.profile.design.ProfileStudioScreen(vm, onClose = { nav.back(); profileReloadKey++ })
            }

            MainDestination.Settings -> {
                val vm = viewModel(key = "settings") { SettingsViewModel(profileRepo) }
                SettingsScreen(
                    viewModel = vm,
                    themeController = themeController,
                    currentTier = user.subscriptionTier,
                    onBack = nav::back,
                    onEditProfile = { nav.push(MainDestination.EditProfile(user.id)) },
                    onEditColors = { nav.push(MainDestination.EditColors) },
                    onSetTier = { tier -> vm.setTier(tier, onTierChanged) },
                    isStaff = isStaff,
                    onOpenAdmin = { nav.push(MainDestination.AdminHome) },
                    onLogout = onLogout,
                    email = user.email,
                    onAccountChanged = onTierChanged,
                    onAccountDeleted = onLogout,
                )
            }

            MainDestination.EditColors -> {
                val vm = viewModel(key = "edit-colors") { ColorThemeViewModel(profileRepo) }
                ColorThemeScreen(vm, onBack = nav::back, onSaved = { nav.back(); profileReloadKey++ })
            }

            is MainDestination.Chat -> {
                val vm = viewModel(key = "chat-${dest.conversationId}") {
                    ChatViewModel(messagingRepo, messagingSocket, s3Uploader, reviewRepo, dest.conversationId, user.id, videoProcessing)
                }
                ChatScreen(
                    myColors = myColors,
                    viewModel = vm,
                    onBack = nav::back,
                    onOpenGroupInfo = { nav.push(MainDestination.GroupInfo(it)) },
                    onOpenProfile = onOpenProfile,
                    actions = actions,
                    onOpenObject = onOpenObject,
                    onOpenThread = onOpenThread,
                    onShare = onShare,
                )
            }

            MainDestination.NewMessage -> {
                val vm = viewModel { NewMessageViewModel(messagingRepo) }
                NewMessageScreen(vm, nav::back, onOpenConversation = { nav.back(); nav.push(MainDestination.Chat(it)) })
            }

            is MainDestination.GroupInfo -> {
                val vm = viewModel(key = "group-info-${dest.conversationId}") {
                    GroupInfoViewModel(messagingRepo, s3Uploader, profileRepo, actions, dest.conversationId, user.id)
                }
                GroupInfoScreen(vm, nav::back, onLeft = { nav.back(); nav.back() }, onOpenProfile = onOpenProfile)
            }

            MainDestination.AddCatalog -> {
                val vm = viewModel { AddCatalogViewModel(videoRepo, searchRepo) }
                AddCatalogScreen(
                    viewModel = vm,
                    onBack = nav::back,
                    onOpenCreated = { ct, id -> nav.back(); onOpenObject(ct, id) },
                )
            }

            MainDestination.AdminHome -> {
                val vm = viewModel(key = "admin-home") { AdminHomeViewModel(adminRepo) }
                AdminHomeScreen(
                    viewModel = vm,
                    isSuperuser = user.role == "superuser",
                    onBack = nav::back,
                    onOpenCovers = { nav.push(MainDestination.AdminCovers) },
                    onOpenReports = { category -> nav.push(MainDestination.AdminReports(category)) },
                    onOpenUsers = { nav.push(MainDestination.AdminUsers()) },
                    onOpenAudit = { nav.push(MainDestination.AdminAudit) },
                    onOpenContributors = { nav.push(MainDestination.AdminContributors) },
                )
            }

            MainDestination.AdminContributors -> {
                val vm = viewModel(key = "admin-contributors") { app.musicrant.feature.admin.ContributorsViewModel(adminRepo) }
                val userVm = viewModel(key = "admin-contributors-user") { UserAdminViewModel(adminRepo, autoSearch = false) }
                app.musicrant.feature.admin.ContributorsScreen(
                    viewModel = vm,
                    userViewModel = userVm,
                    isSuperuser = user.role == "superuser",
                    onBack = nav::back,
                    onOpenProfile = onOpenProfile,
                    onOpenObject = onOpenObject,
                )
            }

            MainDestination.AdminCovers -> {
                val vm = viewModel(key = "admin-covers") { CoverQueueViewModel(adminRepo) }
                CoverQueueScreen(
                    viewModel = vm,
                    onBack = nav::back,
                    onOpenProject = { id -> onOpenObject("projects", id) },
                )
            }

            is MainDestination.AdminReports -> {
                val vm = viewModel(key = "admin-reports") { ReportQueueViewModel(adminRepo) }
                LaunchedEffect(dest.category) { vm.setCategory(dest.category) }
                ReportQueueScreen(
                    viewModel = vm,
                    onBack = nav::back,
                    onOpenUser = onOpenProfile,
                    onOpenObject = onOpenObject,
                    // Suspending is a separate decision, so it hands off to the user tools
                    // rather than being buried as a side effect of settling a report.
                    onSuspendUser = { username -> nav.push(MainDestination.AdminUsers(username)) },
                )
            }

            is MainDestination.AdminUsers -> {
                val vm = viewModel(key = "admin-users") { UserAdminViewModel(adminRepo) }
                LaunchedEffect(dest.query) { dest.query?.let(vm::setQuery) }
                UserAdminScreen(
                    viewModel = vm,
                    isSuperuser = user.role == "superuser",
                    onBack = nav::back,
                    onOpenProfile = onOpenProfile,
                )
            }

            MainDestination.AdminAudit -> {
                val vm = viewModel(key = "admin-audit") { AuditLogViewModel(adminRepo) }
                AuditLogScreen(vm, onBack = nav::back)
            }

            is MainDestination.AddCover -> {
                val staff = user.role == "admin" || user.role == "superuser"
                val vm = viewModel(key = "add-cover-${dest.projectId}") {
                    AddCoverViewModel(coverRepo, dest.projectId, staff)
                }
                AddCoverScreen(
                    viewModel = vm,
                    projectTitle = dest.projectTitle,
                    autoApprove = staff,
                    onBack = nav::back,
                    onDone = nav::back,
                )
            }
        }
        }
    }

    }
    // Offline (D18): a slim strip just above the tab bar, never over the content.
    app.musicrant.ui.components.ConnectionBanner()
    AnimatedVisibility(
        visible = showTabBar,
        enter = expandVertically(expandFrom = Alignment.Top),
        exit = shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        MainTabBar(selectedTabIndex = selectedTab, onTap = onTabTap)
    }
    }

    shareTarget?.let { (contentType, objectId) ->
        ShareSheet(contentType, objectId, onDone = { shareTarget = null })
    }
    dmError?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dmError = null },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { dmError = null }) { androidx.compose.material3.Text("OK") } },
            text = { androidx.compose.material3.Text(message) },
        )
    }

    // Drawn last so it floats above every screen.
    InAppBannerHost(
        socket = messagingSocket,
        messaging = messagingRepo,
        currentUserId = user.id,
        openConversationId = { (nav.current as? MainDestination.Chat)?.conversationId },
        onActivityTab = { nav.current == MainDestination.Tabs && selectedTab == 2 },
        onOpen = { target ->
            when (target) {
                is BannerTarget.Conversation -> nav.push(MainDestination.Chat(target.id))
                is BannerTarget.Post -> nav.push(MainDestination.Thread(target.id))
                is BannerTarget.Profile -> nav.push(MainDestination.Profile(target.userId))
                BannerTarget.Activity -> { nav.selectTab(2); nav.resetToRoot() }
                BannerTarget.AdminContributors -> nav.push(MainDestination.AdminContributors)
            }
        },
    )
    }
    }
}
