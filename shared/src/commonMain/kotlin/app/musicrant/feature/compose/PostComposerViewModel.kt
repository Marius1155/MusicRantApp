package app.musicrant.feature.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.platform.PickedMedia
import app.musicrant.core.platform.deleteFile
import app.musicrant.core.platform.pickGalleryMedia
import app.musicrant.core.platform.fileSize
import app.musicrant.core.platform.videoInfo
import app.musicrant.core.platform.videoThumbnail
import app.musicrant.data.catalog.CardData
import app.musicrant.data.giphy.GifItem
import app.musicrant.data.media.PreparedVideo
import app.musicrant.data.media.VideoProcessing
import app.musicrant.data.media.VideoStage
import app.musicrant.data.review.CharLimits
import app.musicrant.data.review.OrderingItemResponse
import app.musicrant.data.review.PostAuthor
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.ReviewResponse
import app.musicrant.data.review.Tier
import app.musicrant.data.search.SearchRepository
import app.musicrant.data.media.S3Uploader
import app.musicrant.ui.components.MAX_VIDEO_MS
import app.musicrant.ui.components.localVideoPath
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many photos and videos a post can carry, together. */
const val MAX_POST_MEDIA = 4

data class ComposerState(
    val text: String = "",
    val textLimit: Int = 560,
    val ordering: List<CardData> = emptyList(),
    /** Photos and videos, in the order they'll show (drag to reorder). */
    val media: List<DraftMedia> = emptyList(),
    /** Where each attached video's early upload is (it starts as soon as it's attached). */
    val videoStages: Map<Long, VideoStage> = emptyMap(),
    /** A just-added video over the length limit: the screen opens the trimmer on it. */
    val mustTrim: Long? = null,
    val gif: GifItem? = null,
    val gifPickerOpen: Boolean = false,
    val pickerOpen: Boolean = false,
    val pickerQuery: String = "",
    val pickerResults: List<CardData> = emptyList(),
    val submitting: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
    /** Editing an existing post: its ranked list, which can't be changed. */
    val lockedOrdering: List<OrderingItemResponse> = emptyList(),
    /** Editing: whether anything differs from the post as it is. */
    val changed: Boolean = true,
    val editing: Boolean = false,
) {
    val hasMedia: Boolean get() = media.isNotEmpty() || gif != null
    val hasOrdering: Boolean get() = ordering.isNotEmpty() || lockedOrdering.isNotEmpty()
    /** Anything worth asking about before throwing it away. */
    val hasContent: Boolean get() = text.isNotBlank() || ordering.isNotEmpty() || hasMedia
    val canAddMedia: Boolean get() = !hasOrdering && gif == null && media.size < MAX_POST_MEDIA
    val canSubmit: Boolean
        get() = changed && (text.isNotBlank() || hasOrdering || hasMedia) && text.length <= textLimit && !submitting
}

/**
 * The post composer, and (with [editing]) the post editor: the same screen with the post's text
 * and media already in it. A post carries text plus up to four photos and videos in any order,
 * OR one GIF, OR a ranked list.
 */
class PostComposerViewModel(
    private val reviews: ReviewRepository,
    private val search: SearchRepository,
    @Suppress("unused") private val s3Uploader: S3Uploader,
    tier: String = Tier.FREE,
    @Suppress("unused") private val videoProcessing: VideoProcessing,
    private val uploader: PostUploader,
    /** Who's posting: shown on the pending copy of the post. */
    private val author: PostAuthor? = null,
    /** The post being edited; null = a new post. */
    private val editing: ReviewResponse? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(initialState(tier))
    val ui: StateFlow<ComposerState> = _ui.asStateFlow()
    private var pickerJob: Job? = null
    private var nextKey = 1L

    // Each attached video's early upload, by key.
    private val prepared = mutableMapOf<Long, PreparedVideo>()
    private val stageJobs = mutableMapOf<Long, Job>()
    // Set once the post has been handed to the background: the uploads must outlive this screen.
    private var handedOff = false

    private fun initialState(tier: String): ComposerState {
        val post = editing ?: return ComposerState(textLimit = CharLimits.post(tier))
        val gif = post.media.firstOrNull { it.kind == "gif" }?.let { GifItem(it.url, it.width, it.height) }
        return ComposerState(
            textLimit = CharLimits.post(tier),
            text = post.text,
            media = post.media.filter { it.kind != "gif" }.map { DraftMedia.Existing(nextKey++, it) },
            gif = gif,
            lockedOrdering = post.ordering.orEmpty(),
            editing = true,
            changed = false,
        )
    }

    override fun onCleared() {
        // Closed without posting: the uploads have no use.
        if (!handedOff) prepared.values.forEach { it.cancel() }
    }

    /** Every change goes through here, so an edit knows whether there's anything to save. */
    private fun change(f: (ComposerState) -> ComposerState) = _ui.update { st ->
        val next = f(st)
        if (editing == null) next else next.copy(changed = differs(next))
    }

    private fun differs(s: ComposerState): Boolean {
        val post = editing ?: return true
        return s.text.trim() != post.text.trim() || mediaChanged(s)
    }

    private fun mediaChanged(s: ComposerState): Boolean {
        val post = editing ?: return true
        val originalGif = post.media.firstOrNull { it.kind == "gif" }?.url
        if (s.gif?.url != originalGif) return true
        val kept = s.media.map { (it as? DraftMedia.Existing)?.media }
        return kept.contains(null) || kept != post.media.filter { it.kind != "gif" }
    }

    fun setText(v: String) = change { it.copy(text = v) }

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
            // Ordering and media are mutually exclusive on a post.
            _ui.value.media.forEach { removeMedia(it.key) }
            change { it.copy(ordering = it.ordering + card, gif = null) }
        }
        // The picker stays open so several can be added in a row; "Done" closes it.
    }

    // Media

    fun addMedia() {
        if (!_ui.value.canAddMedia) return
        viewModelScope.launch {
            val picked = pickGalleryMedia() ?: return@launch
            if (picked.isVideo) addVideo(picked) else addPhoto(picked.bytes)
        }
    }

    /** A cropped photo (camera, gallery). */
    fun addPhoto(bytes: ByteArray) = change { st ->
        if (st.canAddMedia) st.copy(media = st.media + DraftMedia.Photo(nextKey++, bytes), ordering = emptyList()) else st
    }

    /** A clip from the in-app camera, on disk. */
    fun addVideoFile(path: String) {
        viewModelScope.launch {
            if (fileSize(path) <= 0) return@launch
            addVideo(PickedMedia.videoFile(path))
        }
    }

    private suspend fun addVideo(picked: PickedMedia) {
        if (!_ui.value.canAddMedia) return
        val key = nextKey++
        val thumb = videoThumbnail(localVideoPath(picked))
        change { it.copy(media = it.media + DraftMedia.Video(key, picked, thumb), ordering = emptyList()) }
        // Too long to post as is: the trimmer opens, and the trimmed clip is what goes up.
        val info = videoInfo(localVideoPath(picked))
        if (info != null && info.durationMs > MAX_VIDEO_MS + 500) _ui.update { it.copy(mustTrim = key) }
        else startPrepare(key, picked)
    }

    /** The trimmed/cropped clip (from the editor) replaces video [key], keeping its place. */
    fun replaceVideo(key: Long, path: String) {
        viewModelScope.launch {
            if (fileSize(path) <= 0) return@launch
            val picked = PickedMedia.videoFile(path)
            val thumb = videoThumbnail(path)
            val replaced = (_ui.value.media.firstOrNull { it.key == key } as? DraftMedia.Video)?.picked?.path
            cancelPrepare(key)
            // The untrimmed copy is no longer needed (it can be gigabytes); the trimmed one replaces it.
            if (replaced != null && replaced != path) deleteFile(replaced)
            change { st ->
                st.copy(
                    media = st.media.map { if (it.key == key) DraftMedia.Video(key, picked, thumb) else it },
                    mustTrim = if (st.mustTrim == key) null else st.mustTrim,
                )
            }
            startPrepare(key, picked)
        }
    }

    /** The trimmer was closed on a clip that's still too long: it can't be posted. */
    fun rejectUntrimmed(key: Long) {
        removeMedia(key)
        _ui.update { it.copy(mustTrim = null, error = "Videos can be up to ${MAX_VIDEO_MS / 1000} seconds. Trim it to post it.") }
    }

    /** Swap photo [key] for its cropped version. */
    fun replacePhoto(key: Long, bytes: ByteArray) = change { st ->
        st.copy(media = st.media.map { if (it.key == key && it is DraftMedia.Photo) DraftMedia.Photo(key, bytes) else it })
    }

    fun removeMedia(key: Long) {
        cancelPrepare(key)
        change { st -> st.copy(media = st.media.filterNot { it.key == key }, videoStages = st.videoStages - key) }
    }

    /** Drag-to-reorder: the piece at [from] moves to [to]. */
    fun moveMedia(from: Int, to: Int) = change { st ->
        val l = st.media.toMutableList()
        if (from !in l.indices || to !in l.indices || from == to) return@change st
        l.add(to, l.removeAt(from))
        st.copy(media = l)
    }

    private fun startPrepare(key: Long, video: PickedMedia) {
        val p = uploader.prepareVideo(video)
        prepared[key] = p
        stageJobs[key] = viewModelScope.launch {
            p.stage.collect { st -> _ui.update { it.copy(videoStages = it.videoStages + (key to st)) } }
        }
    }

    private fun cancelPrepare(key: Long) {
        prepared.remove(key)?.cancel()
        stageJobs.remove(key)?.cancel()
    }

    fun showError(message: String) = _ui.update { it.copy(error = message) }

    fun openGifPicker() = _ui.update { it.copy(gifPickerOpen = true) }
    fun closeGifPicker() = _ui.update { it.copy(gifPickerOpen = false) }
    fun setGif(gif: GifItem) {
        if (!_ui.value.hasMedia && !_ui.value.hasOrdering) change { it.copy(gif = gif) }
        closeGifPicker()
    }

    fun clearGif() = change { it.copy(gif = null) }

    fun removeFromOrdering(index: Int) = change {
        it.copy(ordering = it.ordering.toMutableList().also { l -> if (index in l.indices) l.removeAt(index) })
    }

    fun move(index: Int, up: Boolean) = change {
        val l = it.ordering.toMutableList()
        val to = if (up) index - 1 else index + 1
        if (index in l.indices && to in l.indices) l.add(to, l.removeAt(index))
        it.copy(ordering = l)
    }

    /**
     * Hands the post (or the edit) to [PostUploader] and closes: a new post shows at the top of
     * the feed as "Posting…" right away, an edit updates the post in place once saved; both go
     * up in the background, and a failure is notified.
     */
    fun submit() {
        val s = _ui.value
        if (!s.canSubmit) return
        handedOff = true
        val draft = PostDraft(
            text = s.text,
            ordering = s.ordering,
            gif = s.gif,
            items = s.media,
            prepared = prepared.toMap(),
        )
        val post = editing
        if (post != null) uploader.submitEdit(post.id, draft, mediaChanged(s))
        else uploader.submit(draft, author)
        _ui.update { it.copy(done = true) }
    }
}
