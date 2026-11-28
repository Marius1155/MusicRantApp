package app.musicrant.feature.search

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.components.CompactTextField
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.ContentType
import app.musicrant.data.catalog.toCard
import app.musicrant.data.search.BrowseEntry
import app.musicrant.data.search.UserSearchResult
import app.musicrant.feature.detail.iconFor
import app.musicrant.feature.main.PostActions
import app.musicrant.feature.premium.PremiumPaywall
import app.musicrant.ui.components.ArtworkPreviewCard
import app.musicrant.ui.components.railCardWidth
import app.musicrant.ui.components.CatalogArtwork
import app.musicrant.ui.components.CatalogListRow
import app.musicrant.ui.components.IconText
import app.musicrant.ui.components.contentIcon
import app.musicrant.ui.components.PagedColumn
import app.musicrant.ui.components.PostCard
import app.musicrant.ui.components.SectionTitle
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.StarRow
import app.musicrant.ui.components.TierMark
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.LocalIsDark
import app.musicrant.ui.theme.resolve
import coil3.compose.AsyncImage

/**
 * Search has three faces, and the field decides which: untouched it's Browse (what's worth seeing
 * today), tapped it's your history, typed it's results. All three are built from the same rails,
 * cards and section headings the detail pages use.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenCard: (CardData) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenThread: (Long) -> Unit,
    actions: PostActions,
    onOpenObject: (String, Long) -> Unit,
    onShare: (String, Long) -> Unit,
    userTier: String,
    onAddCatalog: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val recentQueries by viewModel.recentQueries.collectAsStateWithLifecycle()
    val recentObjects by viewModel.recentObjects.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SearchField(
            query = ui.query,
            active = ui.mode != SearchMode.BROWSE,
            onQueryChange = viewModel::onQueryChange,
            onFocusChange = viewModel::onFocusChange,
            onSubmit = viewModel::submit,
            onClear = viewModel::clearQuery,
        )

        if (ui.mode == SearchMode.RESULTS) {
            SegmentedPills(
                options = SearchCategory.entries.map { it.label() },
                selectedIndex = ui.category.ordinal,
                onSelect = { viewModel.onCategory(SearchCategory.entries[it]) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        when (ui.mode) {
            SearchMode.BROWSE -> BrowseContent(ui, userTier, onOpenCard, onOpenThread, onOpenProfile, onOpenObject, onShare, actions, onAddCatalog)
            SearchMode.RECENTS -> RecentsContent(
                queries = recentQueries,
                objects = recentObjects,
                onQueryTap = viewModel::applyRecentQuery,
                onClearQueries = viewModel::clearRecentQueries,
                onClearObjects = viewModel::clearRecentObjects,
                onOpenCard = onOpenCard,
                userTier = userTier,
                onAddCatalog = onAddCatalog,
            )
            SearchMode.RESULTS -> ResultsContent(ui, userTier, onOpenCard, onOpenProfile, onOpenThread, actions, onOpenObject, onShare, viewModel::loadMore, onAddCatalog)
        }
    }
}

// MARK: field

@Composable
private fun SearchField(
    query: String,
    active: Boolean,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    CompactTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .onFocusChanged { onFocusChange(it.isFocused) },
        placeholder = { Text("Music, users, posts…") },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
            focusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
        ),
        leadingIcon = { AppIcon(AppIcons.Search, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingIcon = {
            if (active) {
                AppIcon(
                    AppIcons.Close,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onClear).padding(12.dp),
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
    )
}

// MARK: browse

@Composable
private fun BrowseContent(
    ui: SearchUiState,
    userTier: String,
    onOpenCard: (CardData) -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onShare: (String, Long) -> Unit,
    actions: PostActions,
    onAddCatalog: () -> Unit,
) {
    val browse = ui.browse
    if (browse == null) {
        CenterBox {
            if (ui.browseLoading) CircularProgressIndicator()
            else Text("Nothing to browse right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (browse.featured.isNotEmpty()) {
            item { SectionTitle("Featured") }
            item {
                // Featured gets the big treatment: artwork beside its blurb on the entity's own
                // color, so the editorial line has somewhere to live.
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(browse.featured) { entry -> FeaturedHero(entry, onOpenCard) }
                }
            }
        }
        if (browse.popular.isNotEmpty()) {
            item { SectionTitle("Popular right now") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(browse.popular) { entry ->
                        entry.toCard()?.let { card ->
                            ArtworkPreviewCard(
                                card = card,
                                icon = iconFor(card.contentType),
                                subtitle = card.subtitle,
                                width = railCardWidth(card.contentType, 153.dp),
                                aspect = if (ContentType.isWide(card.contentType)) 16f / 9f else 1f,
                                circle = card.contentType == ContentType.ARTISTS,
                                onClick = { onOpenCard(card) },
                            )
                        }
                    }
                }
            }
        }
        if (browse.hotPosts.isNotEmpty()) {
            item { SectionTitle("What people are saying") }
            items(browse.hotPosts, key = { it.id }) { post ->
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
                )
            }
        }
        item { AddToCatalogRow(userTier, onAddCatalog) }
    }
}

/**
 * The featured card: a wide colored plate with the artwork on the left and the editorial line,
 * title, credit and rating stacked beside it.
 */
@Composable
private fun FeaturedHero(entry: BrowseEntry, onOpenCard: (CardData) -> Unit) {
    val card = entry.toCard() ?: return
    val colors = card.colors?.resolve(LocalIsDark.current)
    val box = colors?.primary ?: MaterialTheme.colorScheme.surfaceVariant
    val onBox = colors?.onPrimary ?: MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .width(300.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(box)
            .clickable { onOpenCard(card) }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatalogArtwork(card, modifier = Modifier.size(110.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            entry.featuredMessage?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    message.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = onBox.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconText(
                icon = contentIcon(card.contentType),
                text = card.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = onBox,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = onBox.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            card.starAverage?.takeIf { it > 0 }?.let { average ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StarRow(average, color = colors?.primaryStar ?: onBox, size = 13.dp)
                    Text(
                        oneDecimal(average),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = onBox,
                    )
                }
            }
        }
    }
}

/** Entry point to the catalog-contribution flow, gated at LOUD. Free users get the paywall. */
@Composable
private fun AddToCatalogRow(userTier: String, onAddCatalog: () -> Unit) {
    var showPaywall by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .clickable { if (Tiers.meets(userTier, Tiers.BASIC)) onAddCatalog() else showPaywall = true }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppIcon(AppIcons.Add, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(
                "Missing a video?",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Add a music video or performance yourself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TierMark(Tiers.BASIC)
    }
    if (showPaywall) PremiumPaywall(currentTier = userTier, onDismiss = { showPaywall = false })
}

// MARK: recents

@Composable
private fun RecentsContent(
    queries: List<String>,
    objects: List<CardData>,
    onQueryTap: (String) -> Unit,
    onClearQueries: () -> Unit,
    onClearObjects: () -> Unit,
    onOpenCard: (CardData) -> Unit,
    userTier: String,
    onAddCatalog: () -> Unit,
) {
    if (queries.isEmpty() && objects.isEmpty()) {
        CenterBox {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcon(AppIcons.History, size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Nothing here yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "What you search for and open will show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (objects.isNotEmpty()) {
            // Straight off the old app: what you looked at last, as artwork you can jump back into.
            item { SectionTitle("Recently viewed", trailing = { ClearAction(onClearObjects) }) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(objects.take(12)) { card ->
                        ArtworkPreviewCard(
                            card = card,
                            icon = iconFor(card.contentType),
                            subtitle = card.subtitle,
                            width = railCardWidth(card.contentType, 130.dp),
                            aspect = if (ContentType.isWide(card.contentType)) 16f / 9f else 1f,
                            circle = card.contentType == ContentType.ARTISTS,
                            onClick = { onOpenCard(card) },
                        )
                    }
                }
            }
        }
        if (queries.isNotEmpty()) {
            item { SectionTitle("Recent searches", trailing = { ClearAction(onClearQueries) }) }
            items(queries) { query ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { onQueryTap(query) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppIcon(AppIcons.History, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        query,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AppIcon(AppIcons.ChevronRight, size = 16.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { AddToCatalogRow(userTier, onAddCatalog) }
    }
}

@Composable
private fun ClearAction(onClick: () -> Unit) {
    Text(
        "Clear",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.clickable(onClick = onClick).padding(4.dp),
    )
}

// MARK: results

@Composable
private fun ResultsContent(
    ui: SearchUiState,
    userTier: String,
    onOpenCard: (CardData) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenThread: (Long) -> Unit,
    actions: PostActions,
    onOpenObject: (String, Long) -> Unit,
    onShare: (String, Long) -> Unit,
    onLoadMore: () -> Unit,
    onAddCatalog: () -> Unit,
) {
    if (ui.loading) {
        CenterBox { CircularProgressIndicator() }
        return
    }
    if (ui.error != null) {
        CenterBox { Text(ui.error, color = MaterialTheme.colorScheme.error) }
        return
    }
    val empty = when (ui.category) {
        SearchCategory.MUSIC -> ui.musicResults.isEmpty()
        SearchCategory.USERS -> ui.userResults.isEmpty()
        SearchCategory.POSTS -> ui.postResults.isEmpty()
    }
    if (empty) {
        Column(Modifier.fillMaxSize()) {
            CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No results for \"${ui.query}\"", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Try a different spelling, or a shorter search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (ui.category == SearchCategory.MUSIC) AddToCatalogRow(userTier, onAddCatalog)
        }
        return
    }
    PagedColumn(loadingMore = ui.loadingMore, hasMore = ui.hasMore, onLoadMore = onLoadMore) {
        when (ui.category) {
            SearchCategory.MUSIC -> items(ui.musicResults) { card -> CatalogListRow(card = card, onClick = { onOpenCard(card) }) }
            SearchCategory.USERS -> items(ui.userResults) { user -> UserRow(user, onOpenProfile) }
            SearchCategory.POSTS -> items(ui.postResults, key = { it.id }) { post ->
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
                )
            }
        }
    }
}

@Composable
private fun UserRow(user: UserSearchResult, onOpenProfile: (Long) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenProfile(user.id) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val name = user.displayName?.takeIf { it.isNotBlank() } ?: user.username
        UserPicture(user.profilePicture, Modifier.size(48.dp), contentDescription = name)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${user.followersCount} followers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { content() }
}

private fun SearchCategory.label() = when (this) {
    SearchCategory.MUSIC -> "Music"
    SearchCategory.USERS -> "Users"
    SearchCategory.POSTS -> "Posts"
}

private fun oneDecimal(value: Double): String {
    val r = (value * 10).toLong()
    return "${r / 10}.${r % 10}"
}
