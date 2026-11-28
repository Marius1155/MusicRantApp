package app.musicrant.feature.thread

import app.musicrant.core.offline.networkMessage
import app.musicrant.core.offline.reloadOnReconnect
import app.musicrant.ui.components.MAX_VIDEO_MS
import app.musicrant.core.platform.videoInfo
import app.musicrant.feature.compose.PostDraft
import app.musicrant.data.media.PreparedVideo
import app.musicrant.data.media.VideoStage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import app.musicrant.data.media.VideoProcessing
import app.musicrant.data.media.VideoProcessingException
import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.core.platform.PickedMedia
import app.musicrant.core.platform.pickGalleryMedia
import app.musicrant.data.catalog.CardData
import app.musicrant.data.giphy.GifItem
import app.musicrant.core.platform.downscaleJpeg
import app.musicrant.core.platform.videoThumbnail
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.review.PostMediaUploadItem
import app.musicrant.data.review.GifRef
import app.musicrant.data.review.OrderingItemReq
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.search.SearchRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Matches the largest post rendition the server generates.
private const val POST_UPLOAD_MAX = 2048

// How far up a reply chain the thread walks; deeper chains start at a "more above" cut.
private const val MAX_ANCESTORS = 12

data class ThreadUiState(
    val post: ReviewResponse? = null,
    // The chain above the post, root first: grandparent, parent, ... (the post itself excluded).
    val ancestors: List<ReviewResponse> = emptyList(),
    // The walk stopped at MAX_ANCESTORS with more still above.
    val ancestorsTruncated: Boolean = false,
    val replies: List<ReviewResponse> = emptyList(),
    /** For a re-reviewed review: every version by its author, oldest first (empty otherwise). */
    val versions: List<ReviewResponse> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val sort: String = "top",
    val nextCursor: Int? = null,
    val loadingMore: Boolean = false,
    val replyText: String = "",
    val sending: Boolean = false,
    // Compact reply composer: replies carry the same media + ordering options as posts.
    val ordering: List<CardData> = emptyList(),
    val photos: List<PickedMedia> = emptyList(), // up to 4
    val video: PickedMedia? = null,
    val videoThumb: ByteArray? = null,
    /** Where the attached video's early upload is (it starts as soon as it's attached). */
    val videoStage: VideoStage? = null,
    /** The attached clip is over a minute: the trimmer opens, and nothing uploads until it's trimmed. */
    val videoMustTrim: Boolean = false,
    val gif: GifItem? = null,
    val gifPickerOpen: Boolean = false,
    val pickerOpen: Boolean = false,
    val pickerQuery: String = "",
    val pickerResults: List<CardData> = emptyList(),
) {
    val hasMedia: Boolean get() = photos.isNotEmpty() || video != null || gif != null
    val hasContent: Boolean get() = replyText.isNotBlank() || ordering.isNotEmpty() || hasMedia
}

class ThreadViewModel(
    private val repo: ReviewRepository,
    private val search: SearchRepository,
    private val s3Uploader: S3Uploader,
    val reviewId: Long,
    private val videoProcessing: VideoProcessing,
    private val uploader: app.musicrant.feature.compose.PostUploader,
    private val author: app.musicrant.data.review.PostAuthor? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(ThreadUiState())
    val ui: StateFlow<ThreadUiState> = _ui.asStateFlow()

    /** The version whose replies are shown; [reviewId] until another version is swiped to. */
    private var activeId = reviewId
    private var pickerJob: Job? = null

    // The attached video's early upload, restarted whenever the video changes (as in the post
    // composer), so a video reply is usually processed before Reply is pressed.
    private var prepared: PreparedVideo? = null
    private var stageJob: Job? = null

    init {
        reloadOnReconnect { load() }
        load()
        viewModelScope.launch {
            _ui.map { it.video }.distinctUntilChanged { a, b -> a === b }.collect { video ->
                prepared?.cancel()
                stageJob?.cancel()
                prepared = null
                _ui.update { it.copy(videoStage = null) }
                if (video == null) return@collect
                // Too long to post: the screen opens the trimmer; the trimmed file replaces it.
                val info = video.path?.let { videoInfo(it) }
                if (info != null && info.durationMs > MAX_VIDEO_MS + 500) {
                    _ui.update { it.copy(videoMustTrim = true) }
                    return@collect
                }
                val p = uploader.prepareVideo(video)
                prepared = p
                stageJob = launch { p.stage.collect { st -> _ui.update { it.copy(videoStage = st) } } }
            }
        }
    }

    override fun onCleared() {
        // Attached but never sent.
        prepared?.cancel()
    }

    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val post = repo.getReview(activeId)
                val page = repo.replies(activeId, _ui.value.sort, cursor = 0)
                _ui.update {
                    it.copy(
                        loading = false, post = post, replies = page.items.map { r -> r.reply }, nextCursor = page.nextCursor,
                        ancestors = listOfNotNull(post.parent),
                    )
                }
                if (post.kind == "review" && post.versionsCount > 1 && _ui.value.versions.isEmpty()) loadVersions()
                loadAncestors(post)
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = e.message) }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = networkMessage()) }
            }
        }
    }

    /**
     * The post embeds only its direct parent, and that one shallow, so the rest of the chain is
     * walked one GET at a time. The parent shows at once; grandparents fill in above it.
     */
    private suspend fun loadAncestors(post: ReviewResponse) {
        val parent = post.parent ?: return
        val chain = ArrayDeque<ReviewResponse>().apply { add(parent) }
        var nextId = parent.parentId
        while (nextId != null && chain.size < MAX_ANCESTORS) {
            val up = runCatching { repo.getReview(nextId) }.getOrNull() ?: break
            chain.addFirst(up)
            _ui.update { it.copy(ancestors = chain.toList()) }
            nextId = up.parentId
        }
        _ui.update { it.copy(ancestors = chain.toList(), ancestorsTruncated = nextId != null) }
    }

    private suspend fun loadVersions() {
        val all = runCatching { repo.history(reviewId) }.getOrNull() ?: return
        if (all.size > 1) _ui.update { it.copy(versions = all.reversed()) }
    }

    /** Swiped to another version of the review: it becomes the post whose replies are shown. */
    fun selectVersion(id: Long) {
        if (id == activeId) return
        val version = _ui.value.versions.firstOrNull { it.id == id } ?: return
        activeId = id
        _ui.update { it.copy(post = version, replies = emptyList(), nextCursor = null, loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = repo.replies(id, _ui.value.sort, cursor = 0)
                if (activeId == id) _ui.update {
                    it.copy(replies = page.items.map { r -> r.reply }, nextCursor = page.nextCursor, loadingMore = false)
                }
            } catch (e: Throwable) {
                if (activeId == id) _ui.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun setSort(sort: String) {
        if (sort == _ui.value.sort) return
        _ui.update { it.copy(sort = sort) }
        load()
    }

    fun loadMore() {
        val cursor = _ui.value.nextCursor ?: return
        if (_ui.value.loadingMore) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = repo.replies(activeId, _ui.value.sort, cursor)
                _ui.update {
                    it.copy(loadingMore = false, replies = (it.replies + page.items.map { r -> r.reply }).distinctBy { r -> r.id }, nextCursor = page.nextCursor)
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun setReplyText(v: String) = _ui.update { it.copy(replyText = v) }

    // Ordered-list picker (mutually exclusive with media, mirroring the post composer).
    fun openPicker() = _ui.update { it.copy(pickerOpen = true) }
    fun closePicker() = _ui.update { it.copy(pickerOpen = false, pickerQuery = "", pickerResults = emptyList()) }

    fun setPickerQuery(q: String) {
        _ui.update { it.copy(pickerQuery = q) }
        pickerJob?.cancel()
        if (q.isBlank()) {
            _ui.update { it.copy(pickerResults = emptyList()) }
            return
        }
        pickerJob = viewModelScope.launch {
            delay(300)
            runCatching { search.searchMusic(q).items }
                .onSuccess { res -> _ui.update { it.copy(pickerResults = res) } }
        }
    }

    fun addToOrdering(card: CardData) {
        if (_ui.value.ordering.none { it.contentType == card.contentType && it.id == card.id }) {
            _ui.update { it.copy(ordering = it.ordering + card, photos = emptyList(), video = null, gif = null) }
        }
        closePicker()
    }

    fun removeFromOrdering(index: Int) = _ui.update {
        it.copy(ordering = it.ordering.toMutableList().also { l -> if (index in l.indices) l.removeAt(index) })
    }

    fun move(index: Int, up: Boolean) = _ui.update {
        val l = it.ordering.toMutableList()
        val to = if (up) index - 1 else index + 1
        if (index in l.indices && to in l.indices) l.add(to, l.removeAt(index))
        it.copy(ordering = l)
    }

    // Media: up to 4 photos OR one video OR one gif (and no ordering).
    fun addMedia() {
        val s = _ui.value
        if (s.gif != null || s.video != null || s.photos.size >= 4) return
        viewModelScope.launch {
            val picked = pickGalleryMedia() ?: return@launch
            val thumb = if (picked.isVideo) picked.path?.let { videoThumbnail(it) } else null
            _ui.update { st ->
                when {
                    picked.isVideo -> if (st.photos.isEmpty() && st.video == null && st.gif == null)
                        st.copy(video = picked, videoThumb = thumb, ordering = emptyList()) else st
                    st.video == null && st.gif == null && st.photos.size < 4 ->
                        st.copy(photos = st.photos + picked, ordering = emptyList())
                    else -> st
                }
            }
        }
    }

    /** A cropped camera photo; joins the photos (up to 4) like a gallery pick. */
    fun addPhoto(bytes: ByteArray) = _ui.update { st ->
        if (st.video == null && st.gif == null && st.photos.size < 4)
            st.copy(photos = st.photos + PickedMedia(bytes, "photo.jpg"), ordering = emptyList()) else st
    }

    fun openGifPicker() = _ui.update { it.copy(gifPickerOpen = true) }
    fun closeGifPicker() = _ui.update { it.copy(gifPickerOpen = false) }
    fun setGif(gif: GifItem) {
        if (!_ui.value.hasMedia) _ui.update { it.copy(gif = gif, ordering = emptyList()) }
        closeGifPicker()
    }

    fun removePhoto(index: Int) = _ui.update {
        it.copy(photos = it.photos.toMutableList().also { l -> if (index in l.indices) l.removeAt(index) })
    }

    fun clearVideo() = _ui.update { it.copy(video = null, videoThumb = null, videoMustTrim = false) }

    /** The trimmer was closed on a clip that's still too long: it can't be sent. */
    fun rejectUntrimmedVideo() = _ui.update {
        it.copy(video = null, videoThumb = null, videoMustTrim = false,
                error = "Videos can be up to ${MAX_VIDEO_MS / 1000} seconds. Trim it to post it.")
    }

    /** A clip from the in-app camera or the editor, on disk: becomes the reply's video. */
    fun setVideoFile(path: String) {
        viewModelScope.launch {
            if (app.musicrant.core.platform.fileSize(path) <= 0) return@launch
            val thumb = videoThumbnail(path)
            _ui.update { st ->
                if (st.photos.isEmpty() && st.gif == null) {
                    st.copy(video = PickedMedia.videoFile(path), videoThumb = thumb, ordering = emptyList(), videoMustTrim = false)
                } else st
            }
        }
    }
    fun clearGif() = _ui.update { it.copy(gif = null) }

    private fun clearedComposer(s: ThreadUiState) = s.copy(
        sending = false, error = null, replyText = "",
        ordering = emptyList(), photos = emptyList(), video = null, videoThumb = null, gif = null,
    )

    /** Same pipeline as a post (see PostUploader): shows here as "Posting…" at once, uploads in the background. */
    fun sendReply() {
        val s = _ui.value
        if (!s.hasContent) return
        // The reply takes over the early upload; clearing the composer must not cancel it.
        val early = if (s.video != null) prepared.also { prepared = null } else null
        uploader.submit(
            PostDraft(
                text = s.replyText, ordering = s.ordering, photos = s.photos,
                video = s.video, videoThumb = s.videoThumb, preparedVideo = early,
                gif = s.gif, parentId = activeId,
            ),
            author,
        )
        _ui.update { clearedComposer(it) }
    }

    init {
        viewModelScope.launch {
            SessionEvents.events.collect { e ->
                when {
                    e is SessionEvent.PostPending && e.post.parentId == activeId ->
                        _ui.update { it.copy(replies = listOf(e.post) + it.replies) }
                    e is SessionEvent.PostPendingDone -> _ui.update { st ->
                        val c = e.created
                        st.copy(replies = if (c == null) st.replies.filter { it.id != e.tempId }
                                          else st.replies.filter { it.id != c.id }.map { if (it.id == e.tempId) c else it })
                    }
                }
            }
        }
    }
}
