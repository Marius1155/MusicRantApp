package app.musicrant.feature.messaging

import app.musicrant.ui.components.CompactTextField
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.musicrant.core.network.ApiException
import app.musicrant.data.giphy.GifItem
import app.musicrant.data.giphy.GifLibrary
import app.musicrant.data.giphy.GifList
import app.musicrant.data.giphy.GiphyConfig
import app.musicrant.data.giphy.GiphyRepository
import app.musicrant.data.giphy.SavedGif
import app.musicrant.data.giphy.giphyIdFromUrl
import app.musicrant.ui.components.AppMenu
import app.musicrant.ui.components.AppMenuItem
import app.musicrant.ui.components.GifImage
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** What the grid is showing. */
private sealed interface GifTab {
    data object Browse : GifTab            // trending, or search results
    data object Saved : GifTab             // everything saved
    data class InList(val list: GifList) : GifTab
}

/**
 * Pick a GIF to send. Browse Giphy (trending / search) or your own saved GIFs and the lists you
 * sort them into. Tap sends; long-press saves it, files it into lists, or removes it. Saved GIFs
 * and lists live on the account, so they're the same on every phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifPickerSheet(onPick: (GifItem) -> Unit, onDismiss: () -> Unit) {
    val giphy: GiphyRepository = koinInject()
    val library: GifLibrary = koinInject()
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf<GifTab>(GifTab.Browse) }
    var browse by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var lists by remember { mutableStateOf<List<GifList>>(emptyList()) }
    // Saved GIFs we know about, by Giphy id: drives the heart badge and the long-press sheet.
    var saved by remember { mutableStateOf<Map<String, SavedGif>>(emptyMap()) }
    var shown by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var acting by remember { mutableStateOf<GifItem?>(null) }
    var newListFor by remember { mutableStateOf<GifItem?>(null) }
    var creatingList by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<GifList?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Bumped on every save/list change, so an open Saved or list tab reloads.
    var version by remember { mutableStateOf(0) }

    suspend fun refreshLists() { lists = runCatching { library.lists() }.getOrDefault(lists) }
    suspend fun refreshSaved() {
        runCatching { library.saved() }.onSuccess { page -> saved = saved + page.items.associateBy { it.giphyId } }
    }

    LaunchedEffect(Unit) { refreshLists(); refreshSaved() }

    // Trending / search results: the first page when the query settles, more as the grid
    // nears its end. Giphy can repeat a GIF across pages, so appends are de-duplicated (the
    // grid keys on the id and would crash on a repeat).
    var browseNext by remember { mutableStateOf<Int?>(null) }
    // Saved / a list: the server's keyset cursor for the next page.
    var shownNext by remember { mutableStateOf<Long?>(null) }
    var loadingMore by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (tab !is GifTab.Browse && query.isNotBlank()) tab = GifTab.Browse
        loading = true
        loadingMore = false
        if (query.isNotBlank()) delay(300)
        val page = runCatching { if (query.isBlank()) giphy.trending() else giphy.search(query) }.getOrNull()
        browse = page?.items.orEmpty().distinctBy { it.id }
        browseNext = page?.nextOffset
        loading = false
    }

    suspend fun fetchSaved(t: GifTab, cursor: Long?) = when (t) {
        GifTab.Browse -> null
        GifTab.Saved -> runCatching { library.saved(cursor = cursor) }.getOrNull()
        is GifTab.InList -> runCatching { library.saved(listId = t.list.id, cursor = cursor) }.getOrNull()
    }

    // Saved / a list: fetched when the tab opens.
    LaunchedEffect(tab, version) {
        loadingMore = false
        val page = fetchSaved(tab, null)
        shown = page?.items.orEmpty().map { it.toItem() }
        shownNext = page?.nextCursor
    }

    // Next page for whichever tab is showing; dropped if the tab or query changed meanwhile.
    fun loadMore() {
        if (loadingMore || loading) return
        val t = tab
        val q = query
        if (t is GifTab.Browse) {
            val offset = browseNext ?: return
            loadingMore = true
            scope.launch {
                val page = runCatching { if (q.isBlank()) giphy.trending(offset) else giphy.search(q, offset) }.getOrNull()
                if (tab is GifTab.Browse && query == q && browseNext == offset) {
                    browse = (browse + page?.items.orEmpty()).distinctBy { it.id }
                    browseNext = page?.nextOffset
                }
                loadingMore = false
            }
        } else {
            val cursor = shownNext ?: return
            loadingMore = true
            scope.launch {
                val page = fetchSaved(t, cursor)
                if (tab == t && shownNext == cursor) {
                    shown = (shown + page?.items.orEmpty().map { it.toItem() }).distinctBy { it.id }
                    shownNext = page?.nextCursor
                }
                loadingMore = false
            }
        }
    }

    fun applySaved(s: SavedGif) {
        saved = saved + (s.giphyId to s)
        version++
        scope.launch { refreshLists() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).navigationBarsPadding().imePadding()) {
            CompactTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search GIPHY") },
                leadingIcon = { AppIcon(AppIcons.Search, size = 20.dp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
            if (!GiphyConfig.isConfigured) {
                Text(
                    "Add giphy.apiKey to local.properties to enable GIFs.",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabPill(if (query.isBlank()) "Trending" else "Results", tab is GifTab.Browse) { tab = GifTab.Browse }
                TabPill("♥ Saved", tab is GifTab.Saved) { tab = GifTab.Saved }
                lists.forEach { list ->
                    Box {
                        var menu by remember(list.id) { mutableStateOf(false) }
                        TabPill(
                            "${list.name} · ${list.count}",
                            (tab as? GifTab.InList)?.list?.id == list.id,
                            onLongClick = { menu = true },
                        ) { tab = GifTab.InList(list) }
                        AppMenu(expanded = menu, onDismiss = { menu = false }) {
                            AppMenuItem("Rename", icon = AppIcons.Edit, onClick = { menu = false; editingList = list })
                            AppMenuItem("Delete list", icon = AppIcons.Delete, destructive = true, onClick = {
                                menu = false
                                scope.launch {
                                    runCatching { library.deleteList(list.id) }
                                        .onSuccess { if ((tab as? GifTab.InList)?.list?.id == list.id) tab = GifTab.Saved; refreshLists() }
                                }
                            })
                        }
                    }
                }
                TabPill("+ New list", false) { creatingList = true }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                     modifier = Modifier.padding(horizontal = 12.dp))
            }

            val items = if (tab is GifTab.Browse) browse else shown
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    tab is GifTab.Browse && loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    items.isEmpty() -> Text(
                        when (tab) {
                            GifTab.Browse -> "No GIFs found."
                            GifTab.Saved -> "Nothing saved yet. Long-press any GIF to save it."
                            is GifTab.InList -> "This list is empty. Long-press a GIF to add it here."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    else -> {
                        val grid = rememberLazyGridState()
                        // Infinite scroll: ask for the next page once within ~2 rows of the end.
                        LaunchedEffect(grid, tab, query) {
                            snapshotFlow {
                                val info = grid.layoutInfo
                                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 7
                            }.distinctUntilChanged().filter { it }.collect { loadMore() }
                        }
                        // A page that didn't fill the screen leaves nothing to scroll: keep loading.
                        LaunchedEffect(items.size, loadingMore) {
                            val info = grid.layoutInfo
                            if (!loadingMore && (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 7) loadMore()
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = grid,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            items(items, key = { it.id }) { gif ->
                                GifTile(gif, isSaved = gif.id in saved, onPick = { onPick(gif) }, onLongPress = { acting = gif })
                            }
                            if (loadingMore) {
                                item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // GIPHY attribution is required by their terms of service.
            Text(
                "Powered by GIPHY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp),
            )
        }
    }

    acting?.let { gif ->
        GifActionsSheet(
            gif = gif,
            saved = saved[gif.id],
            lists = lists,
            onSave = { listIds ->
                scope.launch {
                    runCatching { library.save(gif, listIds) }
                        .onSuccess(::applySaved)
                        .onFailure { e -> error = (e as? ApiException)?.message ?: "Couldn't save that GIF." }
                }
            },
            onSetLists = { s, listIds ->
                scope.launch {
                    runCatching { library.setLists(s.id, listIds) }.onSuccess(::applySaved)
                }
            },
            onUnsave = { s ->
                scope.launch {
                    runCatching { library.unsave(s.id) }.onSuccess {
                        saved = saved - s.giphyId
                        version++
                        refreshLists()
                    }
                }
            },
            onNewList = { newListFor = gif },
            onDismiss = { acting = null },
            error = error,
        )
    }

    if (creatingList || newListFor != null || editingList != null) {
        val renaming = editingList
        GifListNameDialog(
            initial = renaming?.name.orEmpty(),
            renaming = renaming != null,
            onDismiss = { creatingList = false; newListFor = null; editingList = null },
            onConfirm = { name ->
                val target = newListFor
                creatingList = false; newListFor = null; editingList = null
                scope.launch {
                    runCatching {
                        if (renaming != null) library.renameList(renaming.id, name)
                        else {
                            val created = library.createList(name)
                            // Made from a GIF's sheet: that GIF goes straight in.
                            target?.let { gif ->
                                val current = saved[gif.id]?.listIds.orEmpty()
                                applySaved(library.save(gif, current + created.id))
                            }
                            created
                        }
                    }.onFailure { e -> error = (e as? ApiException)?.message ?: "Couldn't save the list." }
                    refreshLists()
                }
            },
        )
    }
}

/** Name a new GIF list, or rename one. Trimmed, at most 60 characters (the server's limit). */
@Composable
private fun GifListNameDialog(initial: String, renaming: Boolean, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (renaming) "Rename list" else "New list") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                              placeholder = { Text("e.g. Reactions") }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) {
                Text(if (renaming) "Save" else "Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * "Save GIF" for a GIF met anywhere else — a chat bubble, a post, the fullscreen viewer: the same
 * sheet as a long-press in the picker, loading whether it's already saved and in which lists.
 * Non-Giphy URLs have nothing to save and close straight away.
 */
@Composable
fun SaveGifSheet(url: String, width: Int = 0, height: Int = 0, onDismiss: () -> Unit) {
    val giphyId = remember(url) { giphyIdFromUrl(url) }
    if (giphyId == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val library: GifLibrary = koinInject()
    val scope = rememberCoroutineScope()
    val gif = remember(url) { GifItem(url, width, height, giphyId) }
    var lists by remember { mutableStateOf<List<GifList>>(emptyList()) }
    var saved by remember { mutableStateOf<SavedGif?>(null) }
    var loading by remember { mutableStateOf(true) }
    var naming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refreshLists() { lists = runCatching { library.lists() }.getOrDefault(lists) }
    fun failed(e: Throwable, fallback: String) { error = (e as? ApiException)?.message ?: fallback }

    LaunchedEffect(giphyId) {
        refreshLists()
        runCatching { library.savedByGiphyId(giphyId) }.onSuccess { saved = it }.onFailure { failed(it, "Couldn't load your saved GIFs.") }
        loading = false
    }

    GifActionsSheet(
        gif = gif,
        saved = saved,
        lists = lists,
        loading = loading,
        error = error,
        onSave = { listIds ->
            scope.launch {
                runCatching { library.save(gif, listIds) }
                    .onSuccess { saved = it; refreshLists() }
                    .onFailure { failed(it, "Couldn't save that GIF.") }
            }
        },
        onSetLists = { s, listIds ->
            scope.launch {
                runCatching { library.setLists(s.id, listIds) }
                    .onSuccess { saved = it; refreshLists() }
                    .onFailure { failed(it, "Couldn't update its lists.") }
            }
        },
        onUnsave = { s -> scope.launch { runCatching { library.unsave(s.id) } } },
        onNewList = { naming = true },
        onDismiss = onDismiss,
    )

    if (naming) {
        GifListNameDialog(
            initial = "",
            renaming = false,
            onDismiss = { naming = false },
            onConfirm = { name ->
                naming = false
                scope.launch {
                    runCatching {
                        val created = library.createList(name)
                        saved = library.save(gif, saved?.listIds.orEmpty() + created.id)
                    }.onFailure { failed(it, "Couldn't make the list.") }
                    refreshLists()
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabPill(label: String, selected: Boolean, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GifTile(gif: GifItem, isSaved: Boolean, onPick: () -> Unit, onLongPress: () -> Unit) {
    Box(
        Modifier.padding(2.dp).height(104.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onPick, onLongClick = onLongPress),
    ) {
        // The grid shows a dozen or more at once, and iOS decodes every frame of each: the
        // 6-frame rendition keeps that to a fraction of the full GIF. The full one is what's sent.
        GifImage(gif.previewUrl ?: gif.url, contentDescription = null, modifier = Modifier.fillMaxSize())
        if (isSaved) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) { AppIcon(AppIcons.Heart, size = 12.dp, tint = Color.White) }
        }
        GiphyBadge(Modifier.align(Alignment.BottomEnd).padding(3.dp))
    }
}

/** Long-press on a GIF: save it, choose its lists, or remove it from saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GifActionsSheet(
    gif: GifItem,
    saved: SavedGif?,
    lists: List<GifList>,
    loading: Boolean = false,
    error: String? = null,
    onSave: (listIds: List<Long>?) -> Unit,
    onSetLists: (SavedGif, List<Long>) -> Unit,
    onUnsave: (SavedGif) -> Unit,
    onNewList: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))) {
                    GifImage(gif.url, contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f)) {
                    Text(if (loading) "…" else if (saved != null) "Saved" else "Not saved", fontWeight = FontWeight.Bold)
                    Text(
                        if (saved != null) "In ${saved.listIds.size} list${if (saved.listIds.size == 1) "" else "s"}"
                        else "Save it to find it again, and sort it into lists.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (saved == null && !loading) {
                    TextButton(onClick = { onSave(null) }) { AppIcon(AppIcons.Heart, size = 18.dp); Text(" Save") }
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                     modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            Text(
                "Lists",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            lists.forEach { list ->
                val inList = saved?.listIds?.contains(list.id) == true
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !loading) {
                        val current = saved?.listIds.orEmpty()
                        val next = if (inList) current - list.id else current + list.id
                        // Adding to a list saves it too; ticking boxes never needs a separate step.
                        if (saved == null) onSave(next) else onSetLists(saved, next)
                    }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = inList, onCheckedChange = null)
                    Text(list.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.count}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                         modifier = Modifier.padding(end = 12.dp))
                }
            }
            TextButton(onClick = onNewList, modifier = Modifier.padding(start = 8.dp)) {
                AppIcon(AppIcons.Add, size = 18.dp); Text(" New list…")
            }
            if (saved != null) {
                TextButton(onClick = { onUnsave(saved); onDismiss() }, modifier = Modifier.padding(start = 8.dp)) {
                    AppIcon(AppIcons.Delete, size = 18.dp, tint = MaterialTheme.colorScheme.error)
                    Text(" Remove from saved", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Small "GIPHY" mark shown on GIF thumbnails (attribution, per GIPHY's terms). */
@Composable
fun GiphyBadge(modifier: Modifier = Modifier) {
    Text(
        "GIPHY",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}
