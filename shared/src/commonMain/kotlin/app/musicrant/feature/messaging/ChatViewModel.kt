package app.musicrant.feature.messaging

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import app.musicrant.ui.components.MAX_VIDEO_MS
import app.musicrant.core.platform.videoInfo
import app.musicrant.core.platform.deleteFile
import app.musicrant.core.platform.fileSize
import app.musicrant.data.media.PreparedVideo
import app.musicrant.data.media.SignedVideoUpload
import app.musicrant.data.media.VideoProcessing
import app.musicrant.data.media.VideoStage
import app.musicrant.ui.components.localVideoPath
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import app.musicrant.data.media.VideoProcessingException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.core.platform.PickedMedia
import app.musicrant.core.platform.pickGalleryMedia
import app.musicrant.data.giphy.GifItem
import app.musicrant.core.platform.downscaleJpegAsync
import app.musicrant.data.media.S3Uploader
import app.musicrant.core.platform.videoThumbnail
import app.musicrant.data.media.sha256Hex
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.messaging.MediaUploadRequest
import app.musicrant.data.messaging.ConversationDetail
import app.musicrant.data.messaging.MessageResponse
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.ViewMediaResponse
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.messaging.ReactionOut
import app.musicrant.data.messaging.SendMessageRequest
import app.musicrant.data.messaging.WsEvent
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Receipt state of the viewer's most-recent sent message. */
enum class Receipt { NONE, SENT, DELIVERED, READ }

// Matches the largest DM rendition the server generates.
private const val DM_UPLOAD_MAX = 2048

data class ChatUiState(
    /** First frame of a pending video, so the attachment preview is not a blank box. */
    val pendingThumb: ByteArray? = null,
    /** Selection mode (started by Forward on a message): which messages are ticked. */
    val selecting: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val forwardSheetOpen: Boolean = false,
    val conversation: ConversationDetail? = null,
    val messages: List<MessageResponse> = emptyList(), // newest first (rendered reversed)
    val loading: Boolean = true,
    val loadingOlder: Boolean = false,
    val olderCursor: Long? = null,
    val error: String? = null,
    val input: String = "",
    val replyingTo: MessageResponse? = null,
    val pendingMedia: PickedMedia? = null,
    /** The attachment was shot with the in-app camera: only then can it be view-once/twice. */
    val pendingFromCamera: Boolean = false,
    /** The attached clip is over a minute: the trimmer opens, and nothing uploads or sends until it's trimmed. */
    val pendingMustTrim: Boolean = false,
    /** null = keep in chat, 1 = view once, 2 = view twice. */
    val pendingViewLimit: Int? = null,
    /** A view-limited photo/video being looked at right now (fetched per view). */
    val viewing: ViewMediaResponse? = null,
    val sending: Boolean = false,
    val typingUserIds: Set<Long> = emptySet(),
    // per other-participant high-water marks (drives receipts)
    val readUpTo: Map<Long, Long> = emptyMap(),
    val deliveredUpTo: Map<Long, Long> = emptyMap(),
    // full posts for shared-review messages, fetched by review id for feed-style rendering
    val sharedPosts: Map<Long, ReviewResponse> = emptyMap(),
)

@OptIn(ExperimentalTime::class)
class ChatViewModel(
    private val repo: MessagingRepository,
    private val socket: MessagingSocket,
    private val s3Uploader: S3Uploader,
    private val reviewRepo: ReviewRepository,
    private val conversationId: Long,
    val currentUserId: Long,
    private val videoProcessing: VideoProcessing,
) : ViewModel() {

    private val _ui = MutableStateFlow(ChatUiState())
    val ui: StateFlow<ChatUiState> = _ui.asStateFlow()

    private var typingStopJob: Job? = null
    private var lastTypingSent = 0L

    // The attached video's early upload (compress, upload, process), started when it's attached.
    private var prepared: PreparedVideo? = null

    init {
        reloadOnReconnect { refresh() }
        socket.ensureStarted()
        socket.focus("conversation:$conversationId")
        load()
        viewModelScope.launch { socket.events.collect(::onEvent) }
        viewModelScope.launch {
            _ui.map { it.pendingMedia }.distinctUntilChanged { a, b -> a === b }.collect { media ->
                // Replaced or removed (send() takes it first, so sending never cancels it).
                prepared?.cancel()
                prepared = null
                if (media == null || !media.isVideo) return@collect
                val info = media.path?.let { videoInfo(it) }
                if (info != null && info.durationMs > MAX_VIDEO_MS + 500) {
                    _ui.update { it.copy(pendingMustTrim = true) }
                    return@collect
                }
                prepared = prepareDm(media)
            }
        }
    }

    private fun prepareDm(media: PickedMedia): PreparedVideo =
        videoProcessing.prepare(localVideoPath(media), "dm", conversationId) { size ->
            val signed = repo.uploadUrl(conversationId, MediaUploadRequest(kind = "video", contentType = "video/mp4", size = size))
            SignedVideoUpload(signed.mediaToken, signed.uploadUrl, signed.headers, signed.contentType(), alreadyStored = signed.deduped)
        }

    override fun onCleared() {
        socket.focus("inbox")
        // Attached but never sent.
        prepared?.cancel()
        super.onCleared()
    }

    /** Re-fetch the latest page without the loading spinner — used when returning to the
     *  foreground, to pick up anything that landed while the socket was closed in the background. */
    fun refresh() = load(silent = true)

    fun load(silent: Boolean = false) {
        if (!silent) _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val conv = repo.conversation(conversationId)
                val page = repo.messages(conversationId)
                val read = mutableMapOf<Long, Long>()
                val delivered = mutableMapOf<Long, Long>()
                conv.participants.filter { it.user.id != currentUserId }.forEach { p ->
                    p.lastReadMessageId?.let { read[p.user.id] = it }
                    p.lastDeliveredMessageId?.let { delivered[p.user.id] = it }
                }
                _ui.update {
                    it.copy(
                        loading = false, conversation = conv, messages = page.items,
                        olderCursor = page.nextCursor, readUpTo = read, deliveredUpTo = delivered,
                    )
                }
                markReadToNewest()
                fetchSharedPosts()
            } catch (e: Throwable) {
                if (!silent) _ui.update { it.copy(loading = false, error = networkMessage("Couldn't load this conversation.")) }
            }
        }
    }

    fun loadOlder() {
        val cursor = _ui.value.olderCursor ?: return
        if (_ui.value.loadingOlder) return
        _ui.update { it.copy(loadingOlder = true) }
        viewModelScope.launch {
            try {
                val page = repo.messages(conversationId, cursor = cursor)
                _ui.update { it.copy(loadingOlder = false, messages = (it.messages + page.items).distinctBy { m -> m.id }, olderCursor = page.nextCursor) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingOlder = false) }
            }
        }
    }

    private fun onEvent(ev: WsEvent) {
        when (ev) {
            is WsEvent.NewMessage -> if (ev.conversationId == conversationId) {
                upsertMessage(ev.message)
                markReadToNewest()
                if (ev.message.shared?.review != null) fetchSharedPosts()
            }
            is WsEvent.EditedMessage -> if (ev.conversationId == conversationId) upsertMessage(ev.message)
            is WsEvent.DeletedMessage -> if (ev.conversationId == conversationId) _ui.update { st ->
                st.copy(messages = st.messages.map { if (it.id == ev.messageId) it.copy(isDeleted = true, text = null, mediaUrl = null) else it })
            }
            is WsEvent.Reaction -> if (ev.conversationId == conversationId) applyReaction(ev.messageId, ev.userId, ev.emoji)
            is WsEvent.Typing -> if (ev.conversationId == conversationId && ev.userId != currentUserId) _ui.update { st ->
                st.copy(typingUserIds = if (ev.isTyping) st.typingUserIds + ev.userId else st.typingUserIds - ev.userId)
            }
            is WsEvent.Read -> if (ev.conversationId == conversationId && ev.userId != currentUserId) _ui.update { st ->
                st.copy(
                    readUpTo = ev.lastReadMessageId?.let { st.readUpTo + (ev.userId to it) } ?: st.readUpTo,
                    deliveredUpTo = ev.lastDeliveredMessageId?.let { st.deliveredUpTo + (ev.userId to it) } ?: st.deliveredUpTo,
                )
            }
            is WsEvent.ConversationChanged -> if (ev.conversationId == conversationId) refreshConversation()
            is WsEvent.Notification -> Unit  // the in-app banner's business, not the chat's
        }
    }

    private fun upsertMessage(msg: MessageResponse) {
        _ui.update { st ->
            val byId = st.messages.indexOfFirst { it.id == msg.id }
            val byClient = msg.clientMsgId?.let { cid -> st.messages.indexOfFirst { it.clientMsgId == cid } } ?: -1
            val idx = if (byId >= 0) byId else byClient
            val list = if (idx >= 0) st.messages.toMutableList().also { it[idx] = msg }
            else (listOf(msg) + st.messages)
            st.copy(messages = list)
        }
    }

    private fun applyReaction(messageId: Long, userId: Long, emoji: String?) {
        _ui.update { st ->
            st.copy(messages = st.messages.map { m ->
                if (m.id != messageId) m
                else {
                    val without = m.reactions.filterNot { it.userId == userId }
                    m.copy(reactions = if (emoji == null) without else without + ReactionOut(userId, emoji))
                }
            })
        }
    }

    /** Fetch the full post for any shared-review message we haven't resolved yet. */
    private fun fetchSharedPosts() {
        val need = _ui.value.messages.mapNotNull { it.shared?.review?.id }.toSet() - _ui.value.sharedPosts.keys
        if (need.isEmpty()) return
        viewModelScope.launch {
            need.forEach { id ->
                runCatching { reviewRepo.getReview(id) }.onSuccess { post ->
                    _ui.update { it.copy(sharedPosts = it.sharedPosts + (id to post)) }
                }
            }
        }
    }

    private fun refreshConversation() = viewModelScope.launch {
        runCatching { repo.conversation(conversationId) }.onSuccess { conv -> _ui.update { it.copy(conversation = conv) } }
    }

    private fun markReadToNewest() {
        val newest = _ui.value.messages.firstOrNull()?.id ?: return
        socket.markRead(conversationId, newest)
        viewModelScope.launch { runCatching { repo.markRead(conversationId, newest) } }
    }

    // Composing

    fun onInputChange(value: String) {
        _ui.update { it.copy(input = value) }
        val now = Clock.System.now().toEpochMilliseconds()
        if (value.isNotEmpty() && now - lastTypingSent > 2000) {
            socket.typing(conversationId, true); lastTypingSent = now
        }
        typingStopJob?.cancel()
        typingStopJob = viewModelScope.launch {
            delay(3000); socket.typing(conversationId, false); lastTypingSent = 0
        }
    }

    // Forwarding, WhatsApp-style: Forward on a message starts selection with that message
    // ticked; more can be ticked, then the picker sends them all. Media is sent on by
    // reference, so nothing is re-uploaded.

    fun startForward(messageId: Long) {
        if (!canSelect(messageId)) return
        _ui.update { it.copy(selecting = true, selectedIds = setOf(messageId), replyingTo = null) }
    }

    fun toggleSelected(messageId: Long) {
        if (!canSelect(messageId)) return
        _ui.update { st ->
            val next = if (messageId in st.selectedIds) st.selectedIds - messageId else st.selectedIds + messageId
            // Unticking the last one ends selection, as in WhatsApp.
            if (next.isEmpty()) st.copy(selecting = false, selectedIds = emptySet()) else st.copy(selectedIds = next)
        }
    }

    fun cancelSelection() = _ui.update { it.copy(selecting = false, selectedIds = emptySet(), forwardSheetOpen = false) }

    fun openForwardSheet() {
        if (_ui.value.selectedIds.isNotEmpty()) _ui.update { it.copy(forwardSheetOpen = true) }
    }

    /** The picker closed; if it sent anything, selection is done too. */
    fun onForwardSheetClosed(sent: Boolean) =
        if (sent) cancelSelection() else _ui.update { it.copy(forwardSheetOpen = false) }

    /** Only messages the server has (positive id) and that still have content can go on. */
    private fun canSelect(messageId: Long): Boolean =
        _ui.value.messages.firstOrNull { it.id == messageId }?.let { it.id > 0 && !it.isDeleted && it.type != "SYSTEM" && it.viewLimit == null } == true

    fun setReplyingTo(msg: MessageResponse?) = _ui.update { it.copy(replyingTo = msg) }

    /**
     * What a failed bubble needs to try again, by client id. The same client id goes back to
     * the server, which treats (sender, client_msg_id) as idempotent: if the first attempt did
     * land and only its response was lost, the retry returns that message instead of a copy.
     */
    private val retries = mutableMapOf<String, suspend () -> MessageResponse>()

    /**
     * Text with a photo or video goes out as two messages, media first. Each is its own
     * attempt with its own failure state, so a failed upload no longer holds the text back.
     */
    fun send() {
        val text = _ui.value.input.trim()
        val media = _ui.value.pendingMedia
        val thumb = _ui.value.pendingThumb
        val viewLimit = _ui.value.pendingViewLimit.takeIf { _ui.value.pendingFromCamera }
        if (text.isEmpty() && media == null) return
        if (_ui.value.pendingMustTrim) return  // the trimmer is open; nothing goes until it's done
        val replyId = _ui.value.replyingTo?.id
        // The video's upload is probably done or under way already; this send takes it over.
        val earlyUpload = if (media?.isVideo == true) prepared.also { prepared = null } else null
        _ui.update {
            it.copy(input = "", replyingTo = null, pendingMedia = null, pendingThumb = null, error = null,
                    pendingFromCamera = false, pendingViewLimit = null)
        }
        socket.typing(conversationId, false); typingStopJob?.cancel()

        // Both bubbles show before anything leaves the device; the server's versions replace
        // them by client_msg_id as they land.
        val mediaClientId = media?.let { nextClientId() }
        val textClientId = if (text.isNotEmpty()) nextClientId() else null
        if (media != null && mediaClientId != null) {
            upsertMessage(optimistic(
                clientId = mediaClientId,
                type = if (media.isVideo) "VIDEO" else "IMAGE",
                replyingToId = replyId,
                preview = if (media.isVideo) thumb else media.bytes,
            ).copy(viewLimit = viewLimit, localVideoPath = if (media.isVideo) localVideoPath(media) else null))
        }
        if (textClientId != null) {
            upsertMessage(optimistic(
                clientId = textClientId, type = "TEXT", text = text,
                replyingToId = if (media == null) replyId else null,
            ))
        }

        // A video send outlives this screen (see VideoProcessing.backgroundScope); photos and
        // text are quick and stay with it.
        val scope = if (media?.isVideo == true) videoProcessing.backgroundScope else viewModelScope
        scope.launch {
            if (media != null && mediaClientId != null) {
                if (media.isVideo) {
                    var upload = earlyUpload
                    attempt(mediaClientId) {
                        // A retry after a failed upload starts a fresh one.
                        val u = upload?.takeIf { it.stage.value != VideoStage.Failed } ?: prepareDm(media).also { upload = it }
                        val job = u.await()
                        repo.send(conversationId, SendMessageRequest(
                            type = "VIDEO", videoJob = job.id, replyingToId = replyId,
                            clientMsgId = mediaClientId, viewLimit = viewLimit,
                        ))
                    }
                } else {
                    attempt(mediaClientId) { sendMedia(media, replyId, mediaClientId, viewLimit) }
                }
            }
            if (textClientId != null) {
                val textReply = if (media == null) replyId else null
                attempt(textClientId) {
                    repo.send(conversationId, SendMessageRequest(
                        type = "TEXT", text = text, replyingToId = textReply, clientMsgId = textClientId,
                    ))
                }
            }
        }
    }

    private suspend fun sendMedia(media: PickedMedia, replyId: Long?, clientId: String, viewLimit: Int?): MessageResponse {
        // Photos only: videos go through VideoProcessing (a processed job), never as bytes.
        val bytes = downscaleJpegAsync(media.bytes, DM_UPLOAD_MAX)
        // Hash first: if this sender already stored these bytes the server says so and there is
        // nothing to upload.
        val digest = sha256Hex(bytes)
        val signed = repo.uploadUrl(conversationId, MediaUploadRequest(
            kind = if (media.isVideo) "video" else "image",
            contentType = if (media.isVideo) "video/mp4" else sniffContentType(bytes),
            size = bytes.size,
            sha256 = digest,
        ))
        if (!signed.deduped) s3Uploader.upload(signed.uploadUrl, signed.headers, signed.contentType(), bytes)
        return repo.send(conversationId, SendMessageRequest(
            type = if (media.isVideo) "VIDEO" else "IMAGE", mediaToken = signed.mediaToken,
            sha256 = digest, replyingToId = replyId, clientMsgId = clientId, viewLimit = viewLimit,
        ))
    }

    /**
     * Runs one send; on failure the bubble turns "Not sent" and keeps [action] for a retry.
     * A network-level failure (dropped socket, timeout) is retried once on its own first: the
     * upload is a plain PUT and the send is idempotent by client id, so repeating is safe.
     * A response from the server (an ApiException) is a real answer and isn't retried.
     */
    private suspend fun attempt(clientId: String, action: suspend () -> MessageResponse) {
        repeat(2) { round ->
            try {
                upsertMessage(action())
                retries.remove(clientId)
                return
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // A server answer, or a clip the server couldn't process: retrying won't help.
                if (e is ApiException || e is VideoProcessingException || round == 1) {
                    retries[clientId] = action
                    markFailed(listOf(clientId))
                    return
                }
                delay(1_500)
            }
        }
    }

    /** Tap on a "Not sent" bubble. */
    fun retry(clientId: String) {
        val action = retries[clientId] ?: return
        _ui.update { st ->
            st.copy(messages = st.messages.map { if (it.clientMsgId == clientId) it.copy(pending = true, failed = false) else it })
        }
        viewModelScope.launch { attempt(clientId, action) }
    }

    @OptIn(ExperimentalTime::class)
    private fun optimistic(
        clientId: String, type: String, text: String? = null,
        replyingToId: Long? = null, preview: ByteArray? = null,
    ) = MessageResponse(
        // Negative so it cannot collide with a real id before the server assigns one.
        id = -Clock.System.now().toEpochMilliseconds(),
        conversationId = conversationId,
        senderId = currentUserId,
        type = type,
        text = text,
        time = Clock.System.now().toString(),
        replyingToId = replyingToId,
        clientMsgId = clientId,
        pending = true,
        localPreview = preview,
    )

    private fun markFailed(clientIds: List<String>) {
        if (clientIds.isEmpty()) return
        _ui.update { st ->
            st.copy(messages = st.messages.map {
                if (it.clientMsgId in clientIds && it.pending) it.copy(pending = false, failed = true) else it
            })
        }
    }

    private fun nextClientId() = "c${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt()}"

    /** Opens the gallery (photo or video) and stashes the pick as a pending attachment; it's
     *  actually uploaded/sent when the user hits send (alongside any typed text). */
    fun pickAttachment() {
        if (_ui.value.pendingMedia != null || _ui.value.sending) return
        viewModelScope.launch {
            val picked = pickGalleryMedia() ?: return@launch
            // The server's poster comes from the transcode, tens of seconds away; pull a frame
            // locally so the attachment is not a blank box in the meantime.
            val thumb = if (picked.isVideo) videoThumbnail(localVideoPath(picked)) else null
            _ui.update { it.copy(pendingMedia = picked, pendingThumb = thumb, pendingFromCamera = false, pendingViewLimit = null) }
        }
    }

    /** A cropped photo to send; [fromCamera] (kept through a re-crop) allows view-once. */
    fun setPendingPhoto(bytes: ByteArray, fromCamera: Boolean = _ui.value.pendingFromCamera) =
        _ui.update {
            it.copy(
                pendingMedia = PickedMedia(bytes, "photo.jpg", isVideo = false), pendingThumb = null,
                pendingFromCamera = fromCamera, pendingViewLimit = if (fromCamera) it.pendingViewLimit else null,
            )
        }

    /** A video just recorded with the in-app camera. */
    /** A clip from the in-app camera (a file it recorded); camera media may be view-once. */
    fun setPendingCameraVideo(path: String) = setPendingVideoFile(path, fromCamera = true)

    /** A clip on disk (camera or editor) becomes the attachment, used as the file it is (D17). */
    fun setPendingVideoFile(path: String, fromCamera: Boolean = _ui.value.pendingFromCamera) {
        viewModelScope.launch {
            if (fileSize(path) <= 0) return@launch
            val video = PickedMedia.videoFile(path, "camera.mp4")
            val thumb = videoThumbnail(path)
            _ui.update {
                it.copy(pendingMedia = video, pendingThumb = thumb, pendingFromCamera = fromCamera, pendingMustTrim = false,
                        pendingViewLimit = if (fromCamera) it.pendingViewLimit else null)
            }
        }
    }

    fun setViewLimit(limit: Int?) = _ui.update { if (it.pendingFromCamera) it.copy(pendingViewLimit = limit) else it }

    /**
     * Open a view-once/twice message: the server counts the view and only then hands out the
     * file. Our copy's count goes up straight away (the server's event confirms it).
     */
    fun openViewLimited(msg: MessageResponse) {
        viewModelScope.launch {
            runCatching { repo.viewMedia(msg.id) }
                .onSuccess { res ->
                    val key = currentUserId.toString()
                    _ui.update { st ->
                        st.copy(
                            viewing = res,
                            messages = st.messages.map {
                                if (it.id == msg.id) it.copy(views = it.views + (key to ((it.views[key] ?: 0) + 1))) else it
                            },
                        )
                    }
                }
                .onFailure { e -> _ui.update { it.copy(error = (e as? ApiException)?.message ?: "Couldn't open it.") } }
        }
    }

    fun closeViewing() = _ui.update { it.copy(viewing = null) }

    fun clearAttachment() = _ui.update {
        it.copy(pendingMedia = null, pendingThumb = null, pendingFromCamera = false, pendingViewLimit = null, pendingMustTrim = false)
    }

    /** The trimmer was closed on a clip that's still too long: it can't be sent. */
    fun rejectUntrimmedPending() = _ui.update {
        it.copy(pendingMedia = null, pendingThumb = null, pendingFromCamera = false, pendingViewLimit = null,
                pendingMustTrim = false, error = "Videos can be up to ${MAX_VIDEO_MS / 1000} seconds. Trim it to send it.")
    }

    fun clearError() = _ui.update { it.copy(error = null) }

    fun sendGif(gif: GifItem) {
        val replyId = _ui.value.replyingTo?.id
        val clientId = nextClientId()
        _ui.update { it.copy(replyingTo = null, error = null) }
        upsertMessage(optimistic(clientId = clientId, type = "GIF", replyingToId = replyId).copy(
            mediaUrl = gif.url, width = gif.width, height = gif.height,
        ))
        viewModelScope.launch {
            attempt(clientId) {
                repo.send(conversationId, SendMessageRequest(
                    type = "GIF", gifUrl = gif.url, width = gif.width, height = gif.height,
                    replyingToId = replyId, clientMsgId = clientId,
                ))
            }
        }
    }

    fun toggleReaction(messageId: Long, emoji: String) {
        val mine = _ui.value.messages.firstOrNull { it.id == messageId }
            ?.reactions?.firstOrNull { it.userId == currentUserId }
        viewModelScope.launch {
            runCatching {
                if (mine?.emoji == emoji) { repo.unreact(messageId); applyReaction(messageId, currentUserId, null) }
                else { repo.react(messageId, emoji); applyReaction(messageId, currentUserId, emoji) }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        // A bubble that never reached the server (negative id) only exists here.
        val local = _ui.value.messages.firstOrNull { it.id == messageId && it.id < 0 }
        if (local != null) {
            local.clientMsgId?.let { retries.remove(it) }
            _ui.update { st -> st.copy(messages = st.messages.filterNot { it.id == messageId }) }
            return
        }
        viewModelScope.launch { runCatching { repo.delete(messageId) } }
    }

    fun editMessage(messageId: Long, text: String) = viewModelScope.launch {
        runCatching { repo.edit(messageId, text) }
            .onSuccess { upsertMessage(it) }
            .onFailure { e -> _ui.update { it.copy(error = (e as? ApiException)?.message ?: "Couldn't edit the message.") } }
    }

    fun accept() = viewModelScope.launch { runCatching { repo.accept(conversationId) }.onSuccess { refreshConversation() } }
    fun decline() = viewModelScope.launch { runCatching { repo.decline(conversationId) } }

    /** Receipt to show under the viewer's latest sent message. */
    fun receiptFor(message: MessageResponse): Receipt {
        if (message.senderId != currentUserId) return Receipt.NONE
        val others = _ui.value.conversation?.participants?.filter { it.user.id != currentUserId } ?: emptyList()
        if (others.isEmpty()) return Receipt.SENT
        val read = _ui.value.readUpTo
        val delivered = _ui.value.deliveredUpTo
        val allRead = others.all { (read[it.user.id] ?: -1L) >= message.id }
        if (allRead) return Receipt.READ
        val anyDelivered = others.any { (delivered[it.user.id] ?: -1L) >= message.id || (read[it.user.id] ?: -1L) >= message.id }
        return if (anyDelivered) Receipt.DELIVERED else Receipt.SENT
    }
}
