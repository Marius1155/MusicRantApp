package app.musicrant.feature.messaging

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.data.messaging.ConversationSummary
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.messaging.WsEvent
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.feature.main.PostActions
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationsUiState(
    val chats: List<ConversationSummary> = emptyList(),
    val refreshing: Boolean = false,
    val requests: List<ConversationSummary> = emptyList(),
    val showRequests: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val preview: InboxPreview? = null,
)

/** The long-press peek at a chat: its latest messages (null while loading) and its options. */
data class InboxPreview(
    val conv: ConversationSummary,
    val messages: List<MessageResponse>? = null,
    val options: ConversationOptionsController,
)

/** How many of the latest messages the long-press preview shows. */
private const val PREVIEW_MESSAGES = 8

/** The inbox: accepted chats + pending message requests, kept fresh by the WebSocket. */
class ConversationsViewModel(
    private val repo: MessagingRepository,
    private val socket: MessagingSocket,
    private val profiles: ProfileRepository,
    private val actions: PostActions,
    private val currentUserId: Long,
) : ViewModel() {

    private val _ui = MutableStateFlow(ConversationsUiState())
    val ui: StateFlow<ConversationsUiState> = _ui.asStateFlow()
    private val pokes = Channel<Unit>(Channel.CONFLATED)

    init {
        reloadOnReconnect { load() }
        socket.ensureStarted()
        socket.focus("inbox")
        load()
        viewModelScope.launch {
            socket.events.collect { ev ->
                when (ev) {
                    is WsEvent.NewMessage, is WsEvent.ConversationChanged, is WsEvent.Read -> pokes.trySend(Unit)
                    else -> {}
                }
            }
        }
        // This ViewModel lives for the whole session, so a busy group chat would otherwise
        // re-fetch the inbox (two requests) for every message and read receipt in it.
        viewModelScope.launch {
            for (poke in pokes) {
                refresh()
                delay(1_000)
            }
        }
    }

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch { refresh(initial = true) }
    }

    fun pullRefresh() {
        if (_ui.value.refreshing) return
        _ui.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            refresh()
            _ui.update { it.copy(refreshing = false) }
        }
    }

    fun showRequests(show: Boolean) = _ui.update { it.copy(showRequests = show) }

    private suspend fun refresh(initial: Boolean = false) {
        try {
            val chats = repo.conversations().items
            val requests = repo.requests().items
            _ui.update { it.copy(loading = false, chats = chats, requests = requests) }
        } catch (e: Throwable) {
            if (initial) _ui.update { it.copy(loading = false, error = networkMessage("Couldn't load your messages.")) }
        }
    }

    /**
     * Opens the long-press preview. It only reads history: no read receipt and no focus change,
     * so the sender doesn't see it as seen and the unread badge stays.
     */
    fun openPreview(conv: ConversationSummary) {
        val options = ConversationOptionsController(
            conv.id, conv.otherUser?.id.takeIf { !conv.isGroup }, conv.muted, conv.mutedUntil,
            viewModelScope, repo, profiles, actions,
        )
        _ui.update { it.copy(preview = InboxPreview(conv, options = options)) }
        viewModelScope.launch {
            val latest = runCatching { repo.messages(conv.id).items }.getOrDefault(emptyList())
                .filter { it.type != "SYSTEM" }
                .take(PREVIEW_MESSAGES)
                .reversed()
            _ui.update { st -> if (st.preview?.conv?.id == conv.id) st.copy(preview = st.preview.copy(messages = latest)) else st }
        }
    }

    /** Closing re-reads the inbox so a mute or block made from the preview shows. */
    fun closePreview() {
        if (_ui.value.preview == null) return
        _ui.update { it.copy(preview = null) }
        viewModelScope.launch { refresh() }
    }

    /** Delete for you, from the preview: gone from the list at once, restored if it fails. */
    fun deleteConversation(preview: InboxPreview) {
        val id = preview.conv.id
        val before = _ui.value
        _ui.update { st -> st.copy(preview = null, chats = st.chats.filterNot { it.id == id }) }
        viewModelScope.launch {
            runCatching { repo.deleteConversation(id) }
                .onSuccess { refresh() }
                .onFailure { _ui.update { it.copy(chats = before.chats, error = "Couldn't delete that chat.") } }
        }
    }

    fun leaveGroup(convId: Long) = viewModelScope.launch {
        _ui.update { it.copy(preview = null) }
        runCatching { repo.removeMember(convId, currentUserId) }.onSuccess { refresh() }
    }

    fun accept(convId: Long) = viewModelScope.launch {
        runCatching { repo.accept(convId) }.onSuccess { refresh() }
    }

    fun decline(convId: Long) = viewModelScope.launch {
        runCatching { repo.decline(convId) }.onSuccess { refresh() }
    }
}
