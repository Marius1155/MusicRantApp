package app.musicrant.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminAction
import app.musicrant.data.admin.AdminRepository
import app.musicrant.data.admin.AdminUser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which slice of the user base the list is showing. */
enum class UserFilter { ALL, SUSPENDED, COMPED }

data class UserAdminUiState(
    val query: String = "",
    val filter: UserFilter = UserFilter.ALL,
    val loading: Boolean = false,
    val results: List<AdminUser> = emptyList(),
    val total: Int = 0,
    /** the account whose sheet is open, kept fresh after every action */
    val selected: AdminUser? = null,
    val history: List<AdminAction> = emptyList(),
    val working: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

/**
 * Finding an account and acting on it. Search is debounced because it runs a LIKE over the
 * users table; every action re-reads the user so the sheet always shows the server's truth
 * rather than an optimistic guess about what a suspension or comp did.
 */
class UserAdminViewModel(
    private val repo: AdminRepository,
    /** False when the caller already knows which account it wants (a profile's overflow menu),
     *  so opening that sheet doesn't also run a pointless list query. */
    autoSearch: Boolean = true,
) : ViewModel() {

    private val _ui = MutableStateFlow(UserAdminUiState())
    val ui: StateFlow<UserAdminUiState> = _ui.asStateFlow()

    private var searchJob: Job? = null

    init {
        if (autoSearch) search()
    }

    fun setQuery(q: String) {
        _ui.update { it.copy(query = q) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            search()
        }
    }

    fun setFilter(filter: UserFilter) {
        if (filter == _ui.value.filter) return
        _ui.update { it.copy(filter = filter) }
        search()
    }

    fun search() {
        val st = _ui.value
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            runCatching {
                repo.users(
                    q = st.query.ifBlank { null },
                    suspended = if (st.filter == UserFilter.SUSPENDED) true else null,
                    comped = if (st.filter == UserFilter.COMPED) true else null,
                )
            }
                .onSuccess { page ->
                    _ui.update {
                        it.copy(loading = false, results = page.items, total = page.total, error = null)
                    }
                }
                .onFailure {
                    _ui.update { it.copy(loading = false, error = "Couldn't search users.") }
                }
        }
    }

    fun select(user: AdminUser) {
        _ui.update { it.copy(selected = user, history = emptyList(), message = null, error = null) }
        viewModelScope.launch {
            val log = runCatching { repo.audit("users", user.id) }.getOrNull()
            // ignore a late response for a sheet the admin already closed
            if (_ui.value.selected?.id == user.id) {
                _ui.update { it.copy(history = log?.items ?: emptyList()) }
            }
        }
    }

    /**
     * Open the sheet for one known account, fetching it first. Used from a profile's overflow
     * menu, where there is a user id but no search behind it.
     */
    fun selectById(userId: Long) {
        _ui.update { it.copy(history = emptyList(), message = null, error = null) }
        viewModelScope.launch {
            runCatching { repo.user(userId) }
                .onSuccess { user -> select(user) }
                .onFailure { _ui.update { it.copy(error = "Couldn't load that account.") } }
        }
    }

    fun dismiss() = _ui.update {
        it.copy(selected = null, history = emptyList(), message = null, error = null)
    }

    fun suspend(userId: Long, duration: String, reason: String?) =
        act("Account suspended.") { repo.suspend(userId, duration, reason) }

    fun unsuspend(userId: Long) = act("Suspension lifted.") { repo.unsuspend(userId) }

    fun close(userId: Long, reason: String?) = act("Account closed.") { repo.close(userId, reason) }

    fun reopen(userId: Long) = act("Account reopened.") { repo.reopen(userId) }

    fun setRole(userId: Long, role: String) = act("Role updated.") { repo.setRole(userId, role) }

    /** Free premium. [lifetime] = theirs until an admin revokes it; no charge either way. */
    fun grantComp(userId: Long, tier: String, lifetime: Boolean, expiresAt: String?, reason: String?) =
        act("Premium granted.") { repo.grantComp(userId, tier, lifetime, expiresAt, reason) }

    fun revokeComp(userId: Long) = act("Premium removed.") { repo.revokeComp(userId) }

    private fun act(done: String, call: suspend () -> AdminUser) {
        if (_ui.value.working) return
        _ui.update { it.copy(working = true, error = null, message = null) }
        viewModelScope.launch {
            runCatching { call() }
                .onSuccess { fresh ->
                    _ui.update { st ->
                        st.copy(
                            working = false,
                            message = done,
                            selected = fresh,
                            results = st.results.map { if (it.id == fresh.id) fresh else it },
                        )
                    }
                    refreshHistory(fresh.id)
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(working = false, error = e.message?.takeIf { m -> m.isNotBlank() }
                            ?: "That didn't go through.")
                    }
                }
        }
    }

    private fun refreshHistory(userId: Long) {
        viewModelScope.launch {
            val log = runCatching { repo.audit("users", userId) }.getOrNull() ?: return@launch
            if (_ui.value.selected?.id == userId) _ui.update { it.copy(history = log.items) }
        }
    }

    fun clearMessages() = _ui.update { it.copy(message = null, error = null) }
}
