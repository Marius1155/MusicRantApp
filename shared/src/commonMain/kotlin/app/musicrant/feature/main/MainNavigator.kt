package app.musicrant.feature.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import app.musicrant.data.catalog.CatalogListSource

/** Screens inside the logged-in area. */
sealed interface MainDestination {
    /** The bottom-tab root (home/search/activity/messages/profile). */
    data object Tabs : MainDestination
    data class Detail(val contentType: String, val id: Long, val title: String) : MainDestination
    data class Reviews(val contentType: String, val objectId: Long, val title: String, val topic: String? = null) : MainDestination
    data class ReviewComposer(val contentType: String, val objectId: Long, val title: String) : MainDestination
    data class Thread(val reviewId: Long) : MainDestination
    data object PostComposer : MainDestination
    /** The composer, opened on one of your posts or replies to edit it. */
    data class EditPost(val post: app.musicrant.data.review.ReviewResponse) : MainDestination
    data class Profile(val userId: Long) : MainDestination
    data class Connections(val userId: Long, val showFollowers: Boolean) : MainDestination
    data class EditProfile(val userId: Long) : MainDestination
    data object EditColors : MainDestination
    /** Pick and rank the favourites shown on your profile. */
    data object EditFavorites : MainDestination
    /** DEAFENING profile builder. */
    data object ProfileStudio : MainDestination
    data object Settings : MainDestination
    data class Chat(val conversationId: Long) : MainDestination
    data object NewMessage : MainDestination
    data class GroupInfo(val conversationId: Long) : MainDestination
    data object AddCatalog : MainDestination
    data class AddCover(val projectId: Long, val projectTitle: String) : MainDestination

    /** Staff-only tools; every screen behind these 403s for a non-admin anyway. */
    data object AdminHome : MainDestination
    data object AdminCovers : MainDestination
    data class AdminReports(val category: String) : MainDestination
    data class AdminUsers(val query: String? = null) : MainDestination
    data object AdminAudit : MainDestination
    /** People adding lots of videos, waiting for review or already approved (D9). */
    data object AdminContributors : MainDestination

    /** The full paginated version of a detail page's rail ("see all"). */
    data class CatalogList(val source: CatalogListSource) : MainDestination

    /** A genre's page: its most popular tracks, albums and artists. */
    data class Genre(val genreId: Long, val title: String) : MainDestination
}

/** One screen on the stack, owning the ViewModels created while it's shown. */
private class NavEntry(val dest: MainDestination) : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

/**
 * Back-stack navigator for the main app: one stack per bottom tab (Instagram-style), each
 * rooted at [MainDestination.Tabs]. Switching tabs keeps every stack where it was. Every
 * pushed screen gets its own ViewModel store, cleared once the screen is popped, so opening a
 * screen again starts it fresh (a composer that finished doesn't come back already "done").
 */
class MainNavigator(tabCount: Int = 5) {
    private val stacks = List(tabCount) { mutableStateListOf(NavEntry(MainDestination.Tabs)) }

    var selectedTab by mutableStateOf(0)
        private set

    private val stack get() = stacks[selectedTab]

    val current: MainDestination get() = stack.last().dest

    val canGoBack: Boolean get() = stack.size > 1

    /** The destination directly beneath [current], rendered under it during a back swipe. */
    val below: MainDestination? get() = if (stack.size >= 2) stack[stack.size - 2].dest else null

    /** From a conversation onward, and in the composers: those get the whole screen, like big apps. */
    val hidesTabBar: Boolean
        get() = stack.any { it.dest is MainDestination.Chat } || current.let {
            it is MainDestination.PostComposer || it is MainDestination.EditPost || it is MainDestination.ReviewComposer
        }

    fun push(dest: MainDestination) {
        stack.add(NavEntry(dest))
    }

    fun back() {
        // The popped screen's ViewModels are cleared when it leaves composition (EntryScope).
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Shows [index]'s stack as it was left. */
    fun selectTab(index: Int) {
        selectedTab = index.coerceIn(0, stacks.lastIndex)
    }

    /** Pop the selected tab back to its root (a re-tap of the tab, or a push deep link). */
    fun resetToRoot() {
        // Only the top screen is on screen; the ones under it are cleared right away.
        while (stack.size > 2) stack.removeAt(stack.lastIndex - 1).viewModelStore.clear()
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /**
     * Scopes [content]'s ViewModels to [dest]'s entry (the top-most one, if it's on the stack
     * twice). The tab host keeps the session-wide store, which outlives the stacks.
     */
    @Composable
    fun EntryScope(dest: MainDestination, content: @Composable () -> Unit) {
        val entry = stack.lastOrNull { it.dest == dest }
        if (entry == null || dest == MainDestination.Tabs) {
            content()
            return
        }
        DisposableEffect(entry) {
            // Leaving composition because another tab is shown is not a pop: keep its state.
            onDispose { if (stacks.none { entry in it }) entry.viewModelStore.clear() }
        }
        CompositionLocalProvider(LocalViewModelStoreOwner provides entry) { content() }
    }
}

@Composable
fun rememberMainNavigator(): MainNavigator = remember { MainNavigator() }
