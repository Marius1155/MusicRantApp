package app.musicrant.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.data.media.ConfirmUploadRequest
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.messaging.ConversationDetail
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.ParticipantOut
import app.musicrant.data.messaging.SharedLink
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.main.PostActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupInfoUiState(
    val conversation: ConversationDetail? = null,
    val loading: Boolean = true,
    val uploadingPicture: Boolean = false,
    val options: ConversationOptionsController? = null,
    val tab: InfoTab = InfoTab.OVERVIEW,
    val media: List<MessageResponse> = emptyList(),
    val links: List<SharedLink> = emptyList(),
    val loadingTab: Boolean = false,
    val working: Boolean = false,
    val error: String? = null,
)

/** Overview is members and settings; the other two are what has been shared in the chat. */
enum class InfoTab { OVERVIEW, MEDIA, LINKS }

/** The API sends roles as enum names (ADMIN / MEMBER). */
val ParticipantOut.isAdmin: Boolean get() = role.equals("ADMIN", ignoreCase = true)

class GroupInfoViewModel(
    private val messaging: MessagingRepository,
    private val uploader: S3Uploader,
    private val profiles: ProfileRepository,
    private val actions: PostActions,
    private val convId: Long,
    private val currentUserId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(GroupInfoUiState())
    val ui: StateFlow<GroupInfoUiState> = _ui.asStateFlow()
    val selfId: Long = currentUserId

    init { load() }

    fun load() {
        viewModelScope.launch {
            runCatching { messaging.conversation(convId) }
                .onSuccess { conv ->
                    val options = ConversationOptionsController(
                        convId, conv.otherUser?.id.takeIf { !conv.isGroup }, conv.muted, conv.mutedUntil,
                        viewModelScope, messaging, profiles, actions,
                    )
                    _ui.update { it.copy(loading = false, conversation = conv, options = options) }
                }
                .onFailure { _ui.update { it.copy(loading = false, error = "Couldn't load group info.") } }
        }
    }

    val isAdmin: Boolean
        get() = _ui.value.conversation?.participants?.firstOrNull { it.user.id == currentUserId }?.isAdmin == true

    fun selectTab(tab: InfoTab) {
        if (_ui.value.tab == tab) return
        _ui.update { it.copy(tab = tab) }
        // Fetched on first open: most visits never leave the overview.
        when (tab) {
            InfoTab.MEDIA -> if (_ui.value.media.isEmpty()) viewModelScope.launch {
                _ui.update { it.copy(loadingTab = true) }
                val items = runCatching { messaging.media(convId).items }.getOrDefault(emptyList())
                _ui.update { it.copy(media = items, loadingTab = false) }
            }
            InfoTab.LINKS -> if (_ui.value.links.isEmpty()) viewModelScope.launch {
                _ui.update { it.copy(loadingTab = true) }
                val items = runCatching { messaging.links(convId).items }.getOrDefault(emptyList())
                _ui.update { it.copy(links = items, loadingTab = false) }
            }
            InfoTab.OVERVIEW -> Unit
        }
    }

    /**
     * [square] comes from the cropper. The server moderates it and extracts its 12 colours,
     * which then colour the conversation (header, bubbles) for everyone.
     */
    fun setPicture(square: ByteArray) {
        if (_ui.value.uploadingPicture) return
        _ui.update { it.copy(uploadingPicture = true, error = null) }
        viewModelScope.launch {
            try {
                val ticket = messaging.pictureUploadUrl(convId, UploadRequest(sniffContentType(square), square.size))
                uploader.upload(ticket.uploadUrl, ticket.headers, ticket.contentType(), square)
                val updated = messaging.setPicture(convId, ConfirmUploadRequest(ticket.mediaToken))
                _ui.update { it.copy(conversation = updated, uploadingPicture = false) }
            } catch (e: Throwable) {
                _ui.update { it.copy(uploadingPicture = false, error = (e as? ApiException)?.message ?: "Couldn't set that picture.") }
            }
        }
    }

    fun removePicture() = act("Couldn't remove the picture.") { _ui.update { st -> st.copy(conversation = messaging.deletePicture(convId)) } }

    fun rename(name: String) {
        val n = name.trim()
        if (n.isBlank()) return
        act("Couldn't rename the group.") { _ui.update { st -> st.copy(conversation = messaging.updateGroup(convId, n)) } }
    }

    /** Followers of yours join; anyone else is invited and shows as "Invited" until they accept. */
    fun addMembers(ids: List<Long>) {
        if (ids.isEmpty()) return
        act("Couldn't add them.") { _ui.update { st -> st.copy(conversation = messaging.addMembers(convId, ids)) } }
    }

    fun removeMember(userId: Long) = act("Couldn't remove them.") { messaging.removeMember(convId, userId); reload() }
    fun promote(userId: Long) = act("Couldn't make them an admin.") { messaging.promoteAdmin(convId, userId); reload() }
    fun demote(userId: Long) = act("Couldn't change their role.") { messaging.demoteAdmin(convId, userId); reload() }

    fun leave(onLeft: () -> Unit) = act("Couldn't leave the group.") { messaging.removeMember(convId, currentUserId); onLeft() }

    fun clearError() = _ui.update { it.copy(error = null) }

    private suspend fun reload() {
        val conv = messaging.conversation(convId)
        _ui.update { it.copy(conversation = conv) }
    }

    private fun act(failure: String, block: suspend () -> Unit) {
        if (_ui.value.working) return
        _ui.update { it.copy(working = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                _ui.update { it.copy(working = false) }
            } catch (e: Throwable) {
                _ui.update { it.copy(working = false, error = (e as? ApiException)?.message ?: failure) }
            }
        }
    }
}
