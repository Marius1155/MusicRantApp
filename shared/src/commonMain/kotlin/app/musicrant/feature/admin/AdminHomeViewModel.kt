package app.musicrant.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminOverview
import app.musicrant.data.admin.AdminRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminHomeUiState(
    val loading: Boolean = true,
    val overview: AdminOverview = AdminOverview(),
    val error: String? = null,
)

/** Backs the admin hub: just the queue depths, refreshed whenever the screen comes back. */
class AdminHomeViewModel(private val repo: AdminRepository) : ViewModel() {

    private val _ui = MutableStateFlow(AdminHomeUiState())
    val ui: StateFlow<AdminHomeUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            runCatching { repo.overview() }
                .onSuccess { o -> _ui.update { it.copy(loading = false, overview = o, error = null) } }
                .onFailure { _ui.update { it.copy(loading = false, error = "Couldn't load the admin overview.") } }
        }
    }
}
