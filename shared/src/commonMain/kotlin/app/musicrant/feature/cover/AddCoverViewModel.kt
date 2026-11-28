package app.musicrant.feature.cover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.cover.CoverRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddCoverUiState(
    /** The cropped square, ready to upload. */
    val bytes: ByteArray? = null,
    val submitting: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

class AddCoverViewModel(
    private val coverRepo: CoverRepository,
    private val projectId: Long,
    private val isStaff: Boolean,
) : ViewModel() {

    private val _ui = MutableStateFlow(AddCoverUiState())
    val ui: StateFlow<AddCoverUiState> = _ui.asStateFlow()

    fun setCropped(bytes: ByteArray) = _ui.update { it.copy(bytes = bytes, error = null) }

    fun submit() {
        val bytes = _ui.value.bytes ?: return
        if (_ui.value.submitting) return
        _ui.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            try {
                coverRepo.addCover(projectId, bytes, autoApprove = isStaff)
                _ui.update { it.copy(submitting = false, done = true) }
            } catch (e: Throwable) {
                _ui.update { it.copy(submitting = false, error = e.message ?: "Couldn't upload that cover.") }
            }
        }
    }
}
