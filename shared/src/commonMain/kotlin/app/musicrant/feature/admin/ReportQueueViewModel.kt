package app.musicrant.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminReport
import app.musicrant.data.admin.AdminRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportQueueUiState(
    val loading: Boolean = true,
    val category: String = "moderation",  // "moderation" | "data"
    val reports: List<AdminReport> = emptyList(),
    val total: Int = 0,
    val working: Long? = null,
    val message: String? = null,
    val error: String? = null,
)

/**
 * The report queue, split into the two buckets the server keeps: moderation reports, where
 * resolving takes the content down, and data reports, where resolving only records that
 * someone dealt with it (the catalog fix itself happens outside the app).
 */
class ReportQueueViewModel(private val repo: AdminRepository) : ViewModel() {

    private val _ui = MutableStateFlow(ReportQueueUiState())
    val ui: StateFlow<ReportQueueUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun setCategory(category: String) {
        if (category == _ui.value.category) return
        _ui.update { it.copy(category = category, reports = emptyList()) }
        load()
    }

    fun load() {
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            runCatching { repo.reports(_ui.value.category, "PENDING") }
                .onSuccess { page ->
                    _ui.update {
                        it.copy(loading = false, reports = page.items, total = page.total, error = null)
                    }
                }
                .onFailure {
                    _ui.update { it.copy(loading = false, error = "Couldn't load reports.") }
                }
        }
    }

    /** Resolve: takes the reported content down for moderation targets. */
    fun resolve(report: AdminReport) = act(report) { repo.resolveReport(report.id) }

    /** Dismiss: the report was unfounded; the content stays. */
    fun dismiss(report: AdminReport) = act(report) { repo.dismissReport(report.id) }

    private fun act(report: AdminReport, call: suspend () -> Unit) {
        if (_ui.value.working != null) return
        _ui.update { it.copy(working = report.id, error = null, message = null) }
        viewModelScope.launch {
            runCatching { call() }
                .onSuccess {
                    // The server settles every pending report on the same target at once, so
                    // drop its siblings from the list too rather than leaving dead rows.
                    _ui.update { st ->
                        st.copy(
                            reports = st.reports.filterNot {
                                it.contentType == report.contentType && it.objectId == report.objectId
                            },
                            total = (st.total - report.reportCount).coerceAtLeast(0),
                            working = null,
                            message = "Report settled.",
                        )
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(working = null, error = e.message?.takeIf { m -> m.isNotBlank() }
                            ?: "That didn't go through.")
                    }
                    load()
                }
        }
    }

    fun clearMessages() = _ui.update { it.copy(message = null, error = null) }
}
