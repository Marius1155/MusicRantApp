package app.musicrant.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.UpdateProfileRequest
import app.musicrant.feature.profile.UsernameStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileSetupUiState(
    val username: String = "",
    val displayName: String = "",
    val usernameStatus: UsernameStatus = UsernameStatus.UNCHANGED,
    val saving: Boolean = false,
    val error: String? = null,
)

/** Social signup only: pick a username (checked live) + display name before the cold-start flow.
 * Prefilled with the auto-generated handle so the user can just continue if they like it. */
class ProfileSetupViewModel(
    private val profileRepo: ProfileRepository,
    private val authRepo: AuthRepository,
    initialUsername: String,
    initialDisplayName: String,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        ProfileSetupUiState(username = initialUsername, displayName = initialDisplayName)
    )
    val ui: StateFlow<ProfileSetupUiState> = _ui.asStateFlow()

    private val originalUsername = initialUsername
    private var usernameJob: Job? = null

    fun setDisplayName(v: String) = _ui.update { it.copy(displayName = v) }

    fun setUsername(v: String) {
        _ui.update { it.copy(username = v) }
        usernameJob?.cancel()
        val t = v.trim()
        when {
            t.equals(originalUsername, ignoreCase = true) -> {
                _ui.update { it.copy(usernameStatus = UsernameStatus.UNCHANGED) }
                return
            }
            t.length < 3 || t.length > 30 || !t.all { c -> c.isLetterOrDigit() || c == '_' } -> {
                _ui.update { it.copy(usernameStatus = UsernameStatus.INVALID) }
                return
            }
        }
        _ui.update { it.copy(usernameStatus = UsernameStatus.CHECKING) }
        usernameJob = viewModelScope.launch {
            delay(400)
            val available = runCatching { authRepo.checkUsername(t) }.getOrNull()
            _ui.update {
                it.copy(usernameStatus = when (available) {
                    true -> UsernameStatus.AVAILABLE
                    false -> UsernameStatus.TAKEN
                    null -> it.usernameStatus
                })
            }
        }
    }

    fun save(onDone: () -> Unit) {
        val s = _ui.value
        if (s.saving) return
        if (s.usernameStatus == UsernameStatus.INVALID || s.usernameStatus == UsernameStatus.TAKEN ||
            s.usernameStatus == UsernameStatus.CHECKING) {
            _ui.update { it.copy(error = "Choose an available username first.") }
            return
        }
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val newName = s.username.trim()
                if (newName.isNotBlank() && !newName.equals(originalUsername, ignoreCase = true)) {
                    profileRepo.changeUsername(newName)
                }
                profileRepo.updateProfile(UpdateProfileRequest(displayName = s.displayName.trim()))
                authRepo.refreshUser()
                _ui.update { it.copy(saving = false) }
                onDone()
            } catch (e: Throwable) {
                _ui.update { it.copy(saving = false, error = "Couldn't save that. Try again.") }
            }
        }
    }
}
