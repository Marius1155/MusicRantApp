package app.musicrant.feature.profile

import app.musicrant.ui.components.Refreshable
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.textOn
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import app.musicrant.ui.components.BlockUserDialog
import app.musicrant.ui.components.ReportSheet
import app.musicrant.ui.components.USER_REPORT_REASONS
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.profile.PublicProfile
import app.musicrant.data.profile.sanitized
import app.musicrant.data.review.ReviewResponse
import app.musicrant.feature.main.PostActions
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.PostCard
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.feature.profile.design.tone
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.runtime.LaunchedEffect
import app.musicrant.ui.theme.AppAccent
import app.musicrant.ui.theme.LocalIsTopScreen
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.musicrant.feature.detail.DetailHeaderBand
import app.musicrant.feature.detail.FloatingArtwork
import app.musicrant.feature.detail.MetaLine
import app.musicrant.feature.detail.Palette
import app.musicrant.feature.detail.abbreviatedCount
import app.musicrant.feature.detail.animatedPalette
import app.musicrant.feature.detail.neutralColors
import app.musicrant.ui.components.TierMark
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.components.rememberImageViewer

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    actions: PostActions,
    onBack: (() -> Unit)?,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenConnections: (userId: Long, showFollowers: Boolean) -> Unit,
    onEditProfile: () -> Unit,
    onMessage: (Long) -> Unit = {},
    onShare: (String, Long) -> Unit = { _, _ -> },
    onOpenSettings: (() -> Unit)? = null,
    /** Staff-only: open the admin tools for this account. Null for everyone else. */
    onManageAccount: (() -> Unit)? = null,
    /** Open Profile Studio (your own profile; DEAFENING, else the paywall). */
    onCustomize: () -> Unit = {},
    /** Open the favourites editor (your own profile). */
    onEditFavorites: () -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    // The category being exported as an image, while that dialog is open.
    var exportingFavorites by remember { mutableStateOf<app.musicrant.data.profile.FavoriteKind?>(null) }
    exportingFavorites?.let { kind ->
        ui.profile?.let { p ->
            app.musicrant.feature.profile.favorites.FavoritesExportDialog(
                username = p.username, favorites = p.favorites, initial = kind,
                onDismiss = { exportingFavorites = null },
            )
        }
    }
    // A DEAFENING member's own design, if they made one (the server only sends it while PRO).
    val rawDesign = ui.profile?.let { p -> p.design?.takeIf { p.subscriptionTier == "pro" } }
    // Kept inside the header even if it was saved otherwise (see sanitized()).
    val design = remember(rawDesign) { rawDesign?.sanitized() }
    val designInk = design?.ink?.let { app.musicrant.feature.profile.design.hex(it, MaterialTheme.colorScheme.onSurface) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
    // Their page background, behind everything (posts included).
    design?.let { app.musicrant.feature.profile.design.DesignedPageBackground(it.page, Modifier.matchParentSize()) }
    // Everything drawn straight on their page takes the theme that reads on its colour.
    val pageTone = design?.page?.background?.tone(MaterialTheme.colorScheme.background)
    app.musicrant.ui.theme.ThemeFor(pageTone) {
    Column(Modifier.fillMaxSize()) {
        val showSettings = onBack == null && onOpenSettings != null
        // Someone else's profile always gets the overflow (mute/report/block); staff also get
        // account management there. Your own never does.
        val showManage = ui.profile?.isSelf == false
        run {
            // The detail pages' bar: back, the name centred, actions on the right. Pushed screens
            // sit under the status bar and need the inset; the own-profile tab is already inset
            // by the Tabs scaffold, so applying it again here doubled the bar height.
            Row(
                Modifier.fillMaxWidth()
                    .then(if (onBack != null) Modifier.statusBarsPadding() else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    AppIcon(
                        AppIcons.Back, size = 24.dp,
                        tint = designInk ?: androidx.compose.material3.LocalContentColor.current,
                        modifier = Modifier.clickable(onClick = onBack).padding(8.dp),
                    )
                } else {
                    Spacer(Modifier.size(40.dp))
                }
                Text(
                    ui.profile?.let { p -> p.displayName?.takeIf { it.isNotBlank() } ?: p.username }.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = designInk ?: Color.Unspecified,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                if (!showManage && !showSettings) Spacer(Modifier.size(40.dp))
                if (showManage) ui.profile?.let { p ->
                    ProfileOverflowMenu(
                        handle = "@${p.username}",
                        muted = p.isMuted,
                        tint = designInk ?: androidx.compose.material3.LocalContentColor.current,
                        onToggleMute = viewModel::toggleMute,
                        onReport = { reason -> actions.reportObject("users", p.id, reason) },
                        onBlock = { viewModel.block { onBack?.invoke() } },
                        onManageAccount = onManageAccount,
                    )
                }
                if (showSettings) {
                    // One gear into the full settings page — the old dropdown couldn't hold
                    // notification, privacy and account settings.
                    AppIcon(
                        AppIcons.Settings, size = 24.dp,
                        tint = designInk ?: androidx.compose.material3.LocalContentColor.current,
                        modifier = Modifier.clickable { onOpenSettings?.invoke() }.padding(8.dp),
                    )
                }
            }
        }
        when {
            ui.loading && ui.profile == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            ui.profile == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(ui.error ?: "Profile unavailable.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = viewModel::load) { Text("Retry") }
                }
            }
            else -> {
                val profile = ui.profile!!
                // Visiting someone lends the app their colour, as opening an album lends it the
                // cover's (only while this profile is the screen on top).
                val isTop = LocalIsTopScreen.current
                LaunchedEffect(profile.id, profile.colors, isTop) {
                    if (!isTop) return@LaunchedEffect
                    profile.colors?.let { c -> AppAccent.set(light = c.resolve(false).secondary, dark = c.resolve(true).secondary) }
                }
                val pinnedIds = profile.pinned.map { it.id }.toSet()
                val sectionItems = when (ui.section) {
                    // pinned posts are shown in their own section above, so drop them here
                    ProfileSection.POSTS -> ui.posts.filter { it.id !in pinnedIds }
                    ProfileSection.REPLIES -> ui.replies
                    ProfileSection.BOOKMARKS -> ui.bookmarks
                }
                Refreshable(refreshing = ui.refreshing, onRefresh = viewModel::refresh) { PagedColumn(
                    loadingMore = ui.loadingMore,
                    hasMore = when (ui.section) {
                        ProfileSection.POSTS -> ui.postsCursor != null
                        ProfileSection.REPLIES -> ui.repliesCursor != null
                        ProfileSection.BOOKMARKS -> ui.bookmarksHasMore
                    },
                    onLoadMore = viewModel::loadMore,
                    state = listState,
                ) {
                    item("header") {
                        if (design != null) {
                            val dark = LocalIsDark.current
                            app.musicrant.feature.profile.design.DesignedProfileHeader(
                                design = design,
                                profile = profile,
                                fallbackAccent = profile.colors?.resolve(dark)?.secondary ?: MaterialTheme.colorScheme.primary,
                                actions = app.musicrant.feature.profile.design.DesignActions(
                                    followBusy = ui.followBusy,
                                    onToggleFollow = viewModel::toggleFollow,
                                    onMessage = { onMessage(profile.id) },
                                    onEditProfile = onEditProfile,
                                    onCustomize = onCustomize,
                                    onOpenConnections = { followers -> onOpenConnections(profile.id, followers) },
                                ),
                            )
                            val tabs = if (profile.isSelf) listOf(ProfileSection.POSTS, ProfileSection.REPLIES, ProfileSection.BOOKMARKS)
                            else listOf(ProfileSection.POSTS, ProfileSection.REPLIES)
                            SegmentedPills(
                                options = tabs.map { sectionLabel(it) },
                                selectedIndex = tabs.indexOf(ui.section).coerceAtLeast(0),
                                onSelect = { viewModel.selectSection(tabs[it]) },
                                accent = app.musicrant.feature.profile.design.hex(design.tabs.fill.colors.firstOrNull(), MaterialTheme.colorScheme.primary),
                                onAccent = app.musicrant.feature.profile.design.hex(design.tabs.ink, Color.White),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        } else {
                            ProfileHeader(
                                profile = profile,
                                section = ui.section,
                                onSelectSection = viewModel::selectSection,
                                followBusy = ui.followBusy,
                                onToggleFollow = viewModel::toggleFollow,
                                onEditProfile = onEditProfile,
                                onCustomize = onCustomize,
                                onMessage = { onMessage(profile.id) },
                                onOpenConnections = onOpenConnections,
                            )
                        }
                    }

                    // Favourites sit above everything in the Posts tab. Nothing picked: nothing
                    // shown, except the invitation to start on your own profile.
                    if (ui.section == ProfileSection.POSTS && (profile.favorites.isNotEmpty() || profile.isSelf)) {
                        item("favorites") {
                            DesignPostCard(design) {
                                app.musicrant.feature.profile.favorites.FavoritesCard(
                                    favorites = profile.favorites,
                                    isSelf = profile.isSelf,
                                    onOpenObject = onOpenObject,
                                    onEdit = onEditFavorites,
                                    onExport = { exportingFavorites = it },
                                )
                            }
                            // On a plain page a rule closes the box, as it does under each post.
                            if (design == null || !design.page.postCards || design.page.background.type == "none") HorizontalDivider()
                        }
                    }

                    // Pinned posts ride at the top of the Posts tab.
                    if (ui.section == ProfileSection.POSTS && profile.pinned.isNotEmpty()) {
                        item("pinned-label") {
                            Row(
                                Modifier.padding(start = 16.dp, top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AppIcon(AppIcons.Pin, size = 14.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "Pinned",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(profile.pinned, key = { "pin-${it.id}" }) { post ->
                            DesignPostCard(design) { PostWithPin(
                                post = post, isSelf = profile.isSelf, pinned = true,
                                onPin = viewModel::pin, onUnpin = viewModel::unpin,
                                actions = actions, onOpenThread = onOpenThread,
                                onOpenObject = onOpenObject, onOpenProfile = onOpenProfile, onShare = onShare,
                            ) }
                        }
                        item("pinned-divider") { HorizontalDivider() }
                    }

                    // Bookmark category chips (self only, Bookmarks tab).
                    if (ui.section == ProfileSection.BOOKMARKS && profile.isSelf) {
                        item("bm-chips") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = ui.selectedCategory == null,
                                    onClick = { viewModel.selectCategory(null) },
                                    label = { Text("All") },
                                )
                                ui.categories.forEach { cat ->
                                    FilterChip(
                                        selected = ui.selectedCategory == cat.id,
                                        onClick = { viewModel.selectCategory(cat.id) },
                                        label = { Text("${cat.name} (${cat.itemCount})") },
                                    )
                                }
                            }
                        }
                    }

                    if (sectionItems.isEmpty() && !ui.loadingMore) {
                        item("empty") {
                            Text(
                                emptyLabel(ui.section, profile.isSelf),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                            )
                        }
                    }
                    items(sectionItems, key = { "${ui.section}-${it.id}" }) { post ->
                        DesignPostCard(design) { PostWithPin(
                            post = post,
                            isSelf = profile.isSelf && ui.section == ProfileSection.POSTS,
                            pinned = post.id in pinnedIds,
                            onPin = viewModel::pin, onUnpin = viewModel::unpin,
                            actions = actions, onOpenThread = onOpenThread,
                            onOpenObject = onOpenObject, onOpenProfile = onOpenProfile, onShare = onShare,
                        ) }
                    }

                } }
            }
        }
    }
    }
    }
}

/**
 * Over a designed background, each post sits on a card (their color, opacity and corners) so
 * it stays readable; otherwise it's drawn as usual.
 */
@Composable
private fun DesignPostCard(design: app.musicrant.data.profile.ProfileDesign?, content: @Composable () -> Unit) {
    val page = design?.page
    if (page == null || !page.postCards || page.background.type == "none") { content(); return }
    val color = app.musicrant.feature.profile.design.hex(page.postCardColor, MaterialTheme.colorScheme.surface)
        .copy(alpha = page.postCardOpacity.coerceIn(0f, 1f))
    // What the card ends up looking like over the page decides light or dark text inside it.
    val under = page.background.tone(MaterialTheme.colorScheme.background) ?: MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(page.postCardCorner.dp))
            .background(color),
    ) { app.musicrant.ui.theme.ThemeFor(color.compositeOver(under), content) }
}

/**
 * The profile, in the album page's language: the person's picture floats over a band in their
 * colour the way a cover floats over its band (DEAFENING members with a banner get the banner
 * as a wide hero instead, fading into the page, with the picture on its lower edge); then a
 * centred name, their @handle as the accent line, a grey meta line, the bio, the actions, and
 * their stats as one coloured bar split by hairlines, like the rating bar.
 */
@Composable
private fun ProfileHeader(
    profile: PublicProfile,
    section: ProfileSection,
    onSelectSection: (ProfileSection) -> Unit,
    followBusy: Boolean,
    onToggleFollow: () -> Unit,
    onEditProfile: () -> Unit,
    onCustomize: () -> Unit,
    onMessage: () -> Unit,
    onOpenConnections: (Long, Boolean) -> Unit,
) {
    val dark = LocalIsDark.current
    val palette = animatedPalette(profile.colors?.resolve(dark) ?: neutralColors())
    val name = profile.displayName?.takeIf { it.isNotBlank() } ?: profile.username
    val banner = profile.bannerPicture?.takeIf { it.isNotBlank() && profile.subscriptionTier == "pro" }

    Column(Modifier.fillMaxWidth()) {
        if (banner != null) BannerHero(banner, profile, palette, name) else BandHero(profile, palette, name)

        // Name + tier, centred like an album title.
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            when (profile.subscriptionTier) {
                "pro" -> TierMark(Tiers.PRO)
                "basic" -> TierMark(Tiers.BASIC)
            }
        }
        // The handle is the accent line (where an album shows its artists).
        Text(
            "@${profile.username}",
            style = MaterialTheme.typography.titleMedium,
            color = palette.accent,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        MetaLine(
            listOfNotNull(
                profile.pronouns.takeIf { it.isNotBlank() },
                if (profile.followsYou && !profile.isSelf) "Follows you" else null,
                if (profile.isFounder) "Founder" else null,
            ),
        )
        if (profile.bio.isNotBlank()) {
            Text(
                profile.bio,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 6.dp),
            )
        }

        ProfileActions(profile, palette, followBusy, onToggleFollow, onEditProfile, onCustomize, onMessage)

        StatsBar(profile, palette, onOpenConnections)

        val tabs = if (profile.isSelf) listOf(ProfileSection.POSTS, ProfileSection.REPLIES, ProfileSection.BOOKMARKS)
        else listOf(ProfileSection.POSTS, ProfileSection.REPLIES)
        SegmentedPills(
            options = tabs.map { sectionLabel(it) },
            selectedIndex = tabs.indexOf(section).coerceAtLeast(0),
            onSelect = { onSelectSection(tabs[it]) },
            accent = palette.box,
            onAccent = palette.onBox,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** Everyone without a banner: the picture floats over a band in their colour, like a cover. */
@Composable
private fun BandHero(profile: PublicProfile, palette: Palette, name: String) {
    DetailHeaderBand(palette, height = { it.square * 0.68f + 28.dp }) { sizes ->
        FloatingArtwork(
            imageUrl = profile.profilePicture,
            width = sizes.square * 0.68f,
            height = sizes.square * 0.68f,
            palette = palette,
            circle = true,
            person = true,
            allowSave = true,
        )
    }
}

/**
 * DEAFENING with a banner: the banner fills a wide hero that fades into the page at the
 * bottom, and the picture sits on that edge, half over it.
 */
@Composable
private fun BannerHero(banner: String, profile: PublicProfile, palette: Palette, name: String) {
    val openBanner = rememberImageViewer()
    val bg = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val heroH = (maxWidth * 0.56f).coerceIn(180.dp, 300.dp)
        val avatar = (maxWidth * 0.39f).coerceIn(118.dp, 170.dp)
        Box(Modifier.fillMaxWidth().height(heroH + avatar / 2)) {
            Box(Modifier.fillMaxWidth().height(heroH).background(palette.box)) {
                AsyncImage(
                    model = banner, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clickable { openBanner(banner) },
                )
                // Fade the banner's lower edge into the page so the picture sits on it softly.
                Box(
                    Modifier.fillMaxWidth().height(heroH * 0.45f).align(Alignment.BottomCenter).background(
                        Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.85f), bg)),
                    ),
                )
            }
            FloatingArtwork(
                imageUrl = profile.profilePicture,
                width = avatar,
                height = avatar,
                palette = palette,
                circle = true,
                person = true,
                allowSave = true,
                modifier = Modifier.align(Alignment.BottomCenter).border(4.dp, bg, CircleShape),
            )
        }
    }
}

/** Follow / Following + Message for others; Edit profile for yourself. Pills in their colour. */
@Composable
private fun ProfileActions(
    profile: PublicProfile,
    palette: Palette,
    followBusy: Boolean,
    onToggleFollow: () -> Unit,
    onEditProfile: () -> Unit,
    onCustomize: () -> Unit,
    onMessage: () -> Unit,
) {
    var paywall by remember { mutableStateOf(false) }
    if (paywall) {
        app.musicrant.feature.premium.PremiumPaywall(currentTier = profile.subscriptionTier, onDismiss = { paywall = false }, startTier = Tiers.PRO)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (profile.isSelf) {
            PillButton("Edit profile", AppIcons.Edit, filled = false, palette = palette, onClick = onEditProfile)
            // Profile Studio is DEAFENING's; everyone else is shown what it is.
            PillButton("Customize", AppIcons.Palette, filled = true, palette = palette, onClick = {
                if (profile.subscriptionTier == "pro") onCustomize() else paywall = true
            })
        } else {
            PillButton(
                if (profile.isFollowing) "Following" else "Follow",
                if (profile.isFollowing) AppIcons.Check else AppIcons.PersonAdd,
                filled = !profile.isFollowing,
                palette = palette,
                enabled = !followBusy,
                onClick = onToggleFollow,
            )
            PillButton("Message", AppIcons.Mail, filled = false, palette = palette, onClick = onMessage)
        }
    }
}

@Composable
private fun PillButton(
    label: String,
    icon: ImageVector,
    filled: Boolean,
    palette: Palette,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val ink = if (filled) palette.onBox else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (filled) palette.box else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(icon, size = 18.dp, tint = ink)
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** The counts as one bar in their colour, split by hairlines like the rating bar. */
@Composable
private fun StatsBar(profile: PublicProfile, palette: Palette, onOpenConnections: (Long, Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp)).background(palette.box).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val stats = listOf(
            Triple(profile.postsCount, "Posts", null),
            Triple(profile.reviewsCount, "Reviews", null),
            Triple(profile.followersCount, "Followers") { onOpenConnections(profile.id, true) },
            Triple(profile.followingCount, "Following") { onOpenConnections(profile.id, false) },
        )
        stats.forEachIndexed { i, (count, label, onClick) ->
            if (i > 0) VerticalDivider(Modifier.height(30.dp), color = palette.onBox.copy(alpha = 0.35f))
            Column(
                Modifier.weight(1f).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(abbreviatedCount(count), color = palette.onBox, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(label, color = palette.onBox.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun sectionLabel(section: ProfileSection): String = when (section) {
    ProfileSection.POSTS -> "Posts"
    ProfileSection.REPLIES -> "Replies"
    ProfileSection.BOOKMARKS -> "Bookmarks"
}

/** Someone else's profile overflow: mute, report, block, and (staff) account management. */
@Composable
private fun ProfileOverflowMenu(
    handle: String,
    muted: Boolean,
    tint: Color,
    onToggleMute: () -> Unit,
    onReport: (String) -> Unit,
    onBlock: () -> Unit,
    onManageAccount: (() -> Unit)?,
) {
    var open by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Box {
        AppIcon(
            AppIcons.MoreHoriz, size = 24.dp, tint = tint,
            modifier = Modifier.clickable { open = true }.padding(8.dp),
        )
        AppMenu(expanded = open, onDismiss = { open = false }) {
            AppMenuItem(
                if (muted) "Unmute $handle" else "Mute $handle",
                icon = AppIcons.PersonOff,
                onClick = { open = false; onToggleMute() },
            )
            AppMenuItem("Report $handle", icon = AppIcons.Flag, destructive = true, onClick = { open = false; reporting = true })
            AppMenuItem("Block $handle", icon = AppIcons.Block, destructive = true, onClick = { open = false; confirmBlock = true })
            onManageAccount?.let { manage ->
                AppMenuItem("Manage account", icon = AppIcons.Shield, onClick = { open = false; manage() })
            }
        }
    }
    if (reporting) {
        ReportSheet(
            subject = handle,
            reasons = USER_REPORT_REASONS,
            onSubmit = { reason -> onReport(reason); reporting = false },
            onDismiss = { reporting = false },
        )
    }
    if (confirmBlock) BlockUserDialog(handle, onConfirm = onBlock, onDismiss = { confirmBlock = false })
}

@Composable
private fun PostWithPin(
    post: ReviewResponse,
    isSelf: Boolean,
    pinned: Boolean,
    onPin: (Long) -> Unit,
    onUnpin: (Long) -> Unit,
    actions: PostActions,
    onOpenThread: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onShare: (String, Long) -> Unit,
) {
    PostCard(
        post = post,
        onOpenThread = onOpenThread,
        onLike = actions::like,
        onRepost = actions::repost,
        onBookmark = actions::bookmark,
        onReport = actions::report,
        onOpenObject = onOpenObject,
        onOpenProfile = onOpenProfile,
        onShare = onShare,
        pinned = pinned,
        onTogglePin = if (isSelf) {
            { if (pinned) onUnpin(post.id) else onPin(post.id) }
        } else null,
    )
}

private fun emptyLabel(section: ProfileSection, isSelf: Boolean): String = when (section) {
    ProfileSection.POSTS -> if (isSelf) "You haven't posted yet." else "No posts yet."
    ProfileSection.REPLIES -> if (isSelf) "You haven't replied to anything yet." else "No replies yet."
    ProfileSection.BOOKMARKS -> "No bookmarks here yet."
}
