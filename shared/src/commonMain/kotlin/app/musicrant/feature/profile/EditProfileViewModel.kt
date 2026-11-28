package app.musicrant.feature.profile

import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.media.ConfirmUploadRequest
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.UploadRequest
import app.musicrant.core.platform.downscaleJpegAsync
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.profile.UpdateProfileRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Twice the largest rendition of each role, so a future cap rise needs no client release.
private const val AVATAR_UPLOAD_MAX = 1024
private const val BANNER_UPLOAD_MAX = 2048

enum class UsernameStatus { UNCHANGED, CHECKING, AVAILABLE, TAKEN, INVALID }

data class EditProfileUiState(
    val displayName: String = "",
    val username: String = "",
    val usernameStatus: UsernameStatus = UsernameStatus.UNCHANGED,
    val bio: String = "",
    val pronouns: String = "",
    val profilePicture: String? = null,
    val bannerPicture: String? = null,
    val isPro: Boolean = false,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val uploadingPicture: Boolean = false,
    val uploadingBanner: Boolean = false,
    val error: String? = null,
)

/** Edits display name / bio / pronouns (PATCH /users/me) and the profile picture + banner
 * (presigned S3 uploads). Custom colors are edited on a separate screen. */
class EditProfileViewModel(
    private val repo: ProfileRepository,
    private val uploader: S3Uploader,
    private val authRepo: AuthRepository,
    private val userId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(EditProfileUiState())
    val ui: StateFlow<EditProfileUiState> = _ui.asStateFlow()

    private var originalUsername = ""
    private var usernameJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                val p = repo.profile(userId)
                originalUsername = p.username
                _ui.update {
                    it.copy(
                        loading = false,
                        displayName = p.displayName ?: "", username = p.username, bio = p.bio, pronouns = p.pronouns,
                        profilePicture = p.profilePicture, bannerPicture = p.bannerPicture,
                        isPro = p.subscriptionTier == "pro",
                    )
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = "Couldn't load your profile.") }
            }
        }
    }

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
            t.length < 3 || t.length > 30 || !t.all { it.isLetterOrDigit() || it == '_' } -> {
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
    fun setBio(v: String) = _ui.update { it.copy(bio = v) }
    fun setPronouns(v: String) = _ui.update { it.copy(pronouns = v) }

    /** [cropped] comes from the cropper, already square and at most 1024px. */
    fun uploadProfilePicture(cropped: ByteArray) {
        if (_ui.value.uploadingPicture) return
        viewModelScope.launch {
            _ui.update { it.copy(uploadingPicture = true, error = null) }
            try {
                // No cache-buster: every upload writes a new version into the URL, so the old
                // one is a different object.
                val bytes = downscaleJpegAsync(cropped, AVATAR_UPLOAD_MAX)
                val ticket = repo.profilePictureUploadUrl(
                    UploadRequest(sniffContentType(bytes), bytes.size)
                )
                uploader.upload(ticket, bytes)
                val acc = repo.confirmProfilePicture(ConfirmUploadRequest(ticket.mediaToken))
                _ui.update { it.copy(uploadingPicture = false, profilePicture = acc.profilePicture) }
                SessionEvents.emit(SessionEvent.ProfileChanged(userId))
            } catch (e: ApiException) {
                _ui.update { it.copy(uploadingPicture = false, error = e.message) }
            } catch (e: Throwable) {
                // Keep the cause: "couldn't upload" with no detail cost us a whole debugging
                // round when S3 was rejecting the PUT.
                _ui.update { it.copy(uploadingPicture = false, error = e.message ?: "Couldn't upload that image.") }
            }
        }
    }

    fun removeProfilePicture() {
        viewModelScope.launch {
            runCatching { repo.deleteProfilePicture() }
                .onSuccess { _ui.update { it.copy(profilePicture = null) }; SessionEvents.emit(SessionEvent.ProfileChanged(userId)) }
                .onFailure { _ui.update { it.copy(error = "Couldn't remove the picture.") } }
        }
    }

    /** [cropped] comes from the cropper at the banner's 3:1 shape. */
    fun uploadBanner(cropped: ByteArray) {
        if (_ui.value.uploadingBanner) return
        viewModelScope.launch {
            _ui.update { it.copy(uploadingBanner = true, error = null) }
            try {
                val bytes = downscaleJpegAsync(cropped, BANNER_UPLOAD_MAX)
                val ticket = repo.bannerUploadUrl(
                    UploadRequest(sniffContentType(bytes), bytes.size)
                )
                uploader.upload(ticket, bytes)
                val acc = repo.confirmBanner(ConfirmUploadRequest(ticket.mediaToken))
                _ui.update { it.copy(uploadingBanner = false, bannerPicture = acc.bannerPicture) }
                SessionEvents.emit(SessionEvent.ProfileChanged(userId))
            } catch (e: ApiException) {
                _ui.update { it.copy(uploadingBanner = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(uploadingBanner = false, error = e.message ?: "Couldn't upload that image.") }
            }
        }
    }

    fun removeBanner() {
        viewModelScope.launch {
            runCatching { repo.deleteBanner() }
                .onSuccess { _ui.update { it.copy(bannerPicture = null) }; SessionEvents.emit(SessionEvent.ProfileChanged(userId)) }
                .onFailure { _ui.update { it.copy(error = "Couldn't remove the banner.") } }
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
                    repo.changeUsername(newName)
                    originalUsername = newName
                }
                repo.updateProfile(
                    UpdateProfileRequest(
                        displayName = _ui.value.displayName.trim(),
                        bio = _ui.value.bio.trim(),
                        pronouns = _ui.value.pronouns.trim(),
                    )
                )
                _ui.update { it.copy(saving = false) }
                SessionEvents.emit(SessionEvent.ProfileChanged(userId))
                onDone()
            } catch (e: ApiException) {
                _ui.update { it.copy(saving = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(saving = false, error = "Couldn't save changes.") }
            }
        }
    }
}
