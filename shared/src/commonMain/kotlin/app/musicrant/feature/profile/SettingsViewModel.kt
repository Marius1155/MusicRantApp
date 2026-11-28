package app.musicrant.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.profile.ChangePasswordRequest
import app.musicrant.data.profile.ChangeEmailRequest
import app.musicrant.data.profile.SetPasswordRequest
import app.musicrant.data.profile.DeviceResponse
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.RelationshipUser
import app.musicrant.data.profile.UpdateSettingsRequest
import app.musicrant.data.profile.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loading: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val blocked: List<RelationshipUser> = emptyList(),
    val muted: List<RelationshipUser> = emptyList(),
    val devices: List<DeviceResponse> = emptyList(),
    /** False for Google/Apple-only accounts (they set a password rather than change one). */
    val hasPassword: Boolean = true,
    /** Typed back to confirm an account deletion. */
    val username: String = "",
    /** The new address a code was sent to, while the change waits for that code. */
    val pendingEmail: String? = null,
    val message: String? = null,
    val error: String? = null,
)

/**
 * Backs the settings screen. Toggles apply optimistically and PATCH just the field that changed;
 * if the server rejects one we reload rather than leaving the UI lying about the stored state.
 */
class SettingsViewModel(private val repo: ProfileRepository) : ViewModel() {

    private val _ui = MutableStateFlow(SettingsUiState())
    val ui: StateFlow<SettingsUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val settings = runCatching { repo.settings() }.getOrNull()
            _ui.update {
                it.copy(
                    loading = false,
                    settings = settings ?: it.settings,
                    error = if (settings == null) "Couldn't load your settings." else null,
                )
            }
            _ui.update { it.copy(blocked = runCatching { repo.blocks() }.getOrDefault(emptyList())) }
            _ui.update { it.copy(muted = runCatching { repo.mutes() }.getOrDefault(emptyList())) }
            _ui.update { it.copy(devices = runCatching { repo.devices() }.getOrDefault(emptyList())) }
            runCatching { repo.me() }.onSuccess { me -> _ui.update { it.copy(hasPassword = me.hasPassword, username = me.username) } }
        }
    }

    private fun patch(local: (UserSettings) -> UserSettings, req: UpdateSettingsRequest) {
        _ui.update { it.copy(settings = local(it.settings)) }
        viewModelScope.launch {
            runCatching { repo.updateSettings(req) }
                .onSuccess { fresh -> _ui.update { it.copy(settings = fresh) } }
                .onFailure { load() }
        }
    }

    fun setPushEnabled(v: Boolean) = patch({ it.copy(pushEnabled = v) }, UpdateSettingsRequest(pushEnabled = v))
    fun setLikes(v: Boolean) = patch({ it.copy(notifLikes = v) }, UpdateSettingsRequest(notifLikes = v))
    fun setReplies(v: Boolean) = patch({ it.copy(notifReplies = v) }, UpdateSettingsRequest(notifReplies = v))
    fun setReposts(v: Boolean) = patch({ it.copy(notifReposts = v) }, UpdateSettingsRequest(notifReposts = v))
    fun setFollows(v: Boolean) = patch({ it.copy(notifFollows = v) }, UpdateSettingsRequest(notifFollows = v))
    fun setMentions(v: Boolean) = patch({ it.copy(notifMentions = v) }, UpdateSettingsRequest(notifMentions = v))
    fun setMessages(v: Boolean) = patch({ it.copy(notifMessages = v) }, UpdateSettingsRequest(notifMessages = v))
    fun setEmailMarketing(v: Boolean) = patch({ it.copy(emailMarketing = v) }, UpdateSettingsRequest(emailMarketing = v))
    fun setMentionPolicy(v: String) = patch({ it.copy(mentionPolicy = v) }, UpdateSettingsRequest(mentionPolicy = v))

    fun unblock(userId: Long) {
        _ui.update { st -> st.copy(blocked = st.blocked.filterNot { it.id == userId }) }
        viewModelScope.launch { runCatching { repo.unblock(userId) }.onFailure { load() } }
    }

    fun unmute(userId: Long) {
        _ui.update { st -> st.copy(muted = st.muted.filterNot { it.id == userId }) }
        viewModelScope.launch { runCatching { repo.unmute(userId) }.onFailure { load() } }
    }

    fun revokeDevice(devicePk: Long) {
        _ui.update { st -> st.copy(devices = st.devices.filterNot { it.id == devicePk }) }
        viewModelScope.launch { runCatching { repo.revokeDevice(devicePk) }.onFailure { load() } }
    }

    fun changePassword(current: String, new: String, confirm: String) {
        if (new != confirm) {
            _ui.update { it.copy(error = "Those passwords don't match.") }
            return
        }
        viewModelScope.launch {
            runCatching { repo.changePassword(ChangePasswordRequest(current, new, confirm)) }
                .onSuccess { _ui.update { it.copy(message = "Password changed.", error = null) } }
                .onFailure { e ->
                    _ui.update { it.copy(error = e.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't change your password.") }
                }
        }
    }

    fun setPassword(new: String, confirm: String) {
        if (new != confirm) {
            _ui.update { it.copy(error = "Those passwords don't match.") }
            return
        }
        viewModelScope.launch {
            runCatching { repo.setPassword(SetPasswordRequest(new, confirm)) }
                .onSuccess { _ui.update { it.copy(hasPassword = true, message = "Password set. You can now also sign in with your email.", error = null) } }
                .onFailure { e -> _ui.update { it.copy(error = e.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't set a password.") } }
        }
    }

    /** Step one: a code goes to the new address (the password proves it's you). */
    fun requestEmailChange(newEmail: String, password: String?) {
        val email = newEmail.trim()
        viewModelScope.launch {
            runCatching { repo.requestEmailChange(ChangeEmailRequest(email, password?.ifBlank { null })) }
                .onSuccess { _ui.update { it.copy(pendingEmail = email, message = "We sent a code to $email.", error = null) } }
                .onFailure { e -> _ui.update { it.copy(error = e.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't start the change.") } }
        }
    }

    /** Step two: the code from that email. [onChanged] refreshes the signed-in account. */
    fun verifyEmailChange(code: String, onChanged: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.verifyEmailChange(code.trim()) }
                .onSuccess { _ui.update { it.copy(pendingEmail = null, message = "Email updated.", error = null) }; onChanged() }
                .onFailure { e -> _ui.update { it.copy(error = e.message?.takeIf { m -> m.isNotBlank() } ?: "That code didn't work.") } }
        }
    }

    fun cancelEmailChange() = _ui.update { it.copy(pendingEmail = null) }

    /** Signs out every session including this one; [onDone] then clears this device. */
    fun logoutEverywhere(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.logoutAll() }
                .onSuccess { onDone() }
                .onFailure { _ui.update { it.copy(error = "Couldn't sign out your other sessions.") } }
        }
    }

    fun deleteAccount(password: String?, confirmUsername: String, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.deleteAccount(password, confirmUsername) }
                .onSuccess { onDone() }
                .onFailure { e ->
                    _ui.update { it.copy(error = e.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't delete your account.") }
                }
        }
    }

    /** Testing-only tier switch (the server gates the endpoint behind a debug flag). */
    fun setTier(tier: String, onChanged: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.setTier(tier) }
                .onSuccess { onChanged() }
                .onFailure { _ui.update { it.copy(error = "Couldn't switch plan.") } }
        }
    }

    fun clearMessages() = _ui.update { it.copy(message = null, error = null) }
}
