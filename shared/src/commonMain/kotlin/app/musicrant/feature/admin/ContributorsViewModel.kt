package app.musicrant.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminContributedVideo
import app.musicrant.data.admin.AdminContributor
import app.musicrant.data.admin.AdminRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** PENDING: passed today's video limit and waiting. TRUSTED: approved past it. */
enum class ContributorTab(val path: String) { PENDING("pending"), TRUSTED("trusted") }

data class ContributorsUiState(
    val tab: ContributorTab = ContributorTab.PENDING,
    val query: String = "",
    val items: List<AdminContributor> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    /** user ids with an approve/dismiss/revoke in flight */
    val working: Set<Long> = emptySet(),
    val message: String? = null,
    val error: String? = null,
    /** whose added videos the sheet is showing */
    val videosFor: AdminContributor? = null,
    val videos: List<AdminContributedVideo> = emptyList(),
    val videosTotal: Int = 0,
    val videosLoading: Boolean = false,
)

/** The two contributor lists (D9), both searchable and paged. */
class ContributorsViewModel(private val repo: AdminRepository) : ViewModel() {

    private val _ui = MutableStateFlow(ContributorsUiState())
    val ui: StateFlow<ContributorsUiState> = _ui.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        load()
    }

    fun setTab(tab: ContributorTab) {
        if (tab == _ui.value.tab) return
        _ui.update { it.copy(tab = tab, items = emptyList(), total = 0) }
        load()
    }

    fun setQuery(q: String) {
        _ui.update { it.copy(query = q) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            load()
        }
    }

    /** First page for the current tab and search. */
    fun load() {
        val st = _ui.value
        loadJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            runCatching { repo.contributors(st.tab.path, st.query.trim().ifBlank { null }) }
                .onSuccess { page ->
                    _ui.update { it.copy(loading = false, items = page.items, total = page.total) }
                }
                .onFailure { _ui.update { it.copy(loading = false, error = "Couldn't load contributors.") } }
        }
    }

    fun loadMore() {
        val st = _ui.value
        if (st.loading || st.loadingMore || st.items.size >= st.total) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching { repo.contributors(st.tab.path, st.query.trim().ifBlank { null }, offset = st.items.size) }
                .onSuccess { page ->
                    _ui.update { cur ->
                        // rows can shift between pages (someone approved meanwhile): keep ids unique
                        val seen = cur.items.map { it.user.id }.toSet()
                        cur.copy(
                            loadingMore = false,
                            items = cur.items + page.items.filter { it.user.id !in seen },
                            total = page.total,
                        )
                    }
                }
                .onFailure { _ui.update { it.copy(loadingMore = false) } }
        }
    }

    fun approve(userId: Long) = act(userId, "Approved. They can now add up to the trusted limit each day.") {
        repo.approveContributor(userId)
    }

    fun dismiss(userId: Long) = act(userId, "Dismissed. They stay at the normal limit.") {
        repo.dismissContributor(userId)
    }

    fun revoke(userId: Long) = act(userId, "Approval removed.") { repo.revokeContributor(userId) }

    /** Every action takes the row out of the tab it was on (pending -> decided, trusted -> not). */
    private fun act(userId: Long, done: String, call: suspend () -> AdminContributor) {
        if (userId in _ui.value.working) return
        _ui.update { it.copy(working = it.working + userId, message = null, error = null) }
        viewModelScope.launch {
            runCatching { call() }
                .onSuccess {
                    _ui.update { st ->
                        st.copy(
                            working = st.working - userId,
                            items = st.items.filterNot { c -> c.user.id == userId },
                            total = (st.total - 1).coerceAtLeast(0),
                            message = done,
                        )
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(working = it.working - userId, error = e.message?.takeIf { m -> m.isNotBlank() }
                            ?: "That didn't go through.")
                    }
                }
        }
    }

    fun openVideos(c: AdminContributor) {
        _ui.update { it.copy(videosFor = c, videos = emptyList(), videosTotal = 0, videosLoading = true) }
        viewModelScope.launch {
            runCatching { repo.contributedVideos(c.user.id) }
                .onSuccess { page ->
                    if (_ui.value.videosFor?.user?.id == c.user.id) {
                        _ui.update { it.copy(videos = page.items, videosTotal = page.total, videosLoading = false) }
                    }
                }
                .onFailure { _ui.update { it.copy(videosLoading = false) } }
        }
    }

    fun loadMoreVideos() {
        val st = _ui.value
        val who = st.videosFor ?: return
        if (st.videosLoading || st.videos.size >= st.videosTotal) return
        _ui.update { it.copy(videosLoading = true) }
        viewModelScope.launch {
            runCatching { repo.contributedVideos(who.user.id, offset = st.videos.size) }
                .onSuccess { page ->
                    _ui.update { cur ->
                        if (cur.videosFor?.user?.id != who.user.id) return@update cur
                        val seen = cur.videos.map { it.contentType to it.id }.toSet()
                        cur.copy(
                            videos = cur.videos + page.items.filter { (it.contentType to it.id) !in seen },
                            videosTotal = page.total,
                            videosLoading = false,
                        )
                    }
                }
                .onFailure { _ui.update { it.copy(videosLoading = false) } }
        }
    }

    fun closeVideos() = _ui.update { it.copy(videosFor = null, videos = emptyList(), videosTotal = 0) }

    fun clearMessages() = _ui.update { it.copy(message = null, error = null) }
}
