package app.musicrant.feature.profile

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.profile.BookmarkCategory
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.PublicProfile
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class ProfileSection { POSTS, REPLIES, BOOKMARKS }

data class ProfileUiState(
    val profile: PublicProfile? = null,
    val loading: Boolean = true,
    /** A pull-to-refresh / re-entry refresh is running (content stays on screen). */
    val refreshing: Boolean = false,
    val error: String? = null,
    val section: ProfileSection = ProfileSection.POSTS,
    val followBusy: Boolean = false,
    // Posts
    val posts: List<ReviewResponse> = emptyList(),
    val postsCursor: Long? = null,
    val postsLoaded: Boolean = false,
    // Replies
    val replies: List<ReviewResponse> = emptyList(),
    val repliesCursor: Long? = null,
    val repliesLoaded: Boolean = false,
    // Bookmarks (self only)
    val categories: List<BookmarkCategory> = emptyList(),
    val selectedCategory: Long? = null, // null = all
    val bookmarks: List<ReviewResponse> = emptyList(),
    val bookmarksOffset: Int = 0,
    val bookmarksHasMore: Boolean = false,
    val bookmarksLoaded: Boolean = false,
    val loadingMore: Boolean = false,
)

/** Drives one user's profile: header, follow toggle, and the posts/replies/bookmarks tabs. */
class ProfileViewModel(
    private val repo: ProfileRepository,
    private val userId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(ProfileUiState())
    val ui: StateFlow<ProfileUiState> = _ui.asStateFlow()

    init {
        reloadOnReconnect { load() }
        load()
        // Keep up with things done elsewhere this session (see SessionEvents).
        viewModelScope.launch {
            SessionEvents.events.collect { e ->
                when (e) {
                    is SessionEvent.ProfileChanged -> if (e.userId == userId) refresh()
                    is SessionEvent.PostCreated -> if (e.post.userId == userId) refresh()
                    // The profile shows it once it's really posted (PostCreated).
                    is SessionEvent.PostPending, is SessionEvent.PostPendingDone -> Unit
                }
            }
        }
    }

    /**
     * Re-fetch the header and whichever list is showing, keeping what's on screen until the new
     * data lands. Used by pull-to-refresh, on re-entry, and when something changed elsewhere.
     */
    fun refresh() {
        // Something changed while a refresh was already on its way: go again after it, or the
        // newest change would be the one that's missed.
        if (_ui.value.refreshing) { refreshAgain = true; return }
        _ui.update { it.copy(refreshing = true, repliesLoaded = false, bookmarksLoaded = false) }
        viewModelScope.launch {
            runCatching { repo.profile(userId) }.onSuccess { fresh -> _ui.update { it.copy(profile = fresh) } }
            when (_ui.value.section) {
                ProfileSection.POSTS -> loadPosts(reset = true)
                ProfileSection.REPLIES -> loadReplies(reset = true)
                ProfileSection.BOOKMARKS -> loadBookmarks(reset = true)
            }.join()
            _ui.update { it.copy(refreshing = false) }
            if (refreshAgain) { refreshAgain = false; refresh() }
        }
    }

    private var refreshAgain = false

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val profile = repo.profile(userId)
                _ui.update { it.copy(loading = false, profile = profile) }
                loadPosts(reset = true)
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = networkMessage()) }
            }
        }
    }

    fun selectSection(section: ProfileSection) {
        _ui.update { it.copy(section = section) }
        when (section) {
            ProfileSection.POSTS -> if (!_ui.value.postsLoaded) loadPosts(reset = true)
            ProfileSection.REPLIES -> if (!_ui.value.repliesLoaded) loadReplies(reset = true)
            ProfileSection.BOOKMARKS -> if (!_ui.value.bookmarksLoaded) loadBookmarks(reset = true)
        }
    }

    fun loadMore() {
        when (_ui.value.section) {
            ProfileSection.POSTS -> if (_ui.value.postsCursor != null) loadPosts(reset = false)
            ProfileSection.REPLIES -> if (_ui.value.repliesCursor != null) loadReplies(reset = false)
            ProfileSection.BOOKMARKS -> if (_ui.value.bookmarksHasMore) loadBookmarks(reset = false)
        }
    }

    fun toggleFollow() {
        val p = _ui.value.profile ?: return
        if (p.isSelf || _ui.value.followBusy) return
        val target = !p.isFollowing
        _ui.update {
            it.copy(
                followBusy = true,
                profile = p.copy(
                    isFollowing = target,
                    followersCount = (p.followersCount + if (target) 1 else -1).coerceAtLeast(0),
                ),
            )
        }
        viewModelScope.launch {
            try {
                if (target) repo.follow(userId) else repo.unfollow(userId)
                _ui.update { it.copy(followBusy = false) }
            } catch (e: Throwable) {
                // revert on failure
                _ui.update {
                    val cur = it.profile ?: p
                    it.copy(
                        followBusy = false,
                        profile = cur.copy(
                            isFollowing = p.isFollowing,
                            followersCount = p.followersCount,
                        ),
                    )
                }
            }
        }
    }

    /** Mute hides their posts and notifications from you; they aren't told. */
    fun toggleMute() {
        val p = _ui.value.profile ?: return
        if (p.isSelf) return
        val target = !p.isMuted
        _ui.update { it.copy(profile = p.copy(isMuted = target)) }
        viewModelScope.launch {
            runCatching { if (target) repo.mute(userId) else repo.unmute(userId) }
                .onFailure { _ui.update { st -> st.copy(profile = st.profile?.copy(isMuted = p.isMuted)) } }
        }
    }

    /** Blocked profiles aren't viewable, so [onBlocked] should leave the page. */
    fun block(onBlocked: () -> Unit) = viewModelScope.launch {
        runCatching { repo.block(userId) }
            .onSuccess { onBlocked() }
            .onFailure { _ui.update { it.copy(error = "Couldn't block them.") } }
    }

    /** Testing-only: switch the current user's tier, then reload and notify the app to refetch /me. */
    fun setTier(tier: String, onChanged: () -> Unit) = viewModelScope.launch {
        runCatching { repo.setTier(tier) }
            .onSuccess { load(); onChanged() }
            .onFailure { _ui.update { it.copy(error = "Couldn't switch tier (test endpoint not deployed yet).") } }
    }

    fun selectCategory(id: Long?) {
        if (_ui.value.selectedCategory == id) return
        _ui.update { it.copy(selectedCategory = id) }
        loadBookmarks(reset = true)
    }

    fun pin(reviewId: Long) = viewModelScope.launch {
        runCatching { repo.pin(reviewId) }.onSuccess { reloadProfileHeader() }
    }

    fun unpin(reviewId: Long) = viewModelScope.launch {
        runCatching { repo.unpin(reviewId) }.onSuccess { reloadProfileHeader() }
    }

    private suspend fun reloadProfileHeader() {
        runCatching { repo.profile(userId) }.onSuccess { fresh -> _ui.update { it.copy(profile = fresh) } }
    }

    private fun loadPosts(reset: Boolean): Job {
        val cursor = if (reset) null else _ui.value.postsCursor
        if (_ui.value.loadingMore && !reset) return Job().apply { complete() }
        _ui.update { it.copy(loadingMore = !reset) }
        return viewModelScope.launch {
            try {
                val page = repo.posts(userId, cursor)
                val items = page.items.map { it.post }
                _ui.update {
                    it.copy(
                        loadingMore = false, postsLoaded = true,
                        posts = if (reset) items else (it.posts + items).distinctBy { p -> p.id },
                        postsCursor = page.nextCursor,
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false, postsLoaded = true) }
            }
        }
    }

    private fun loadReplies(reset: Boolean): Job {
        val cursor = if (reset) null else _ui.value.repliesCursor
        if (_ui.value.loadingMore && !reset) return Job().apply { complete() }
        _ui.update { it.copy(loadingMore = !reset) }
        return viewModelScope.launch {
            try {
                val page = repo.replies(userId, cursor)
                _ui.update {
                    it.copy(
                        loadingMore = false, repliesLoaded = true,
                        replies = if (reset) page.items else (it.replies + page.items).distinctBy { p -> p.id },
                        repliesCursor = page.nextCursor,
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false, repliesLoaded = true) }
            }
        }
    }

    private fun loadBookmarks(reset: Boolean): Job {
        val offset = if (reset) 0 else _ui.value.bookmarksOffset
        if (_ui.value.loadingMore && !reset) return Job().apply { complete() }
        _ui.update { it.copy(loadingMore = !reset) }
        return viewModelScope.launch {
            try {
                if (_ui.value.categories.isEmpty()) {
                    runCatching { repo.bookmarkCategories() }
                        .onSuccess { cats -> _ui.update { it.copy(categories = cats.items) } }
                }
                val cat = _ui.value.selectedCategory
                val page = repo.bookmarks(categoryId = cat, offset = offset)
                val next = offset + page.items.size
                _ui.update {
                    it.copy(
                        loadingMore = false, bookmarksLoaded = true,
                        bookmarks = if (reset) page.items else (it.bookmarks + page.items).distinctBy { p -> p.id },
                        bookmarksOffset = next,
                        bookmarksHasMore = next < page.total,
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false, bookmarksLoaded = true) }
            }
        }
    }
}
