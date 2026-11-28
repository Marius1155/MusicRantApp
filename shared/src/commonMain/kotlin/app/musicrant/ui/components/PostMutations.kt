package app.musicrant.ui.components

import app.musicrant.data.review.MediaResponse
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Session-scoped post edits that every screen showing a post should honour. */
object PostMutations {
    private val _deleted = MutableStateFlow<Set<Long>>(emptySet())
    val deleted: StateFlow<Set<Long>> = _deleted.asStateFlow()

    /**
     * Media that arrived after the post did. A video post is created while the transcode is
     * still running, so its URL and poster are empty at first; when they land, every card
     * already on screen picks them up from here instead of waiting for a refetch.
     */
    private val _media = MutableStateFlow<Map<Long, List<MediaResponse>>>(emptyMap())
    val media: StateFlow<Map<Long, List<MediaResponse>>> = _media.asStateFlow()

    /** Posts edited this session; a card shows the edited version wherever the old one is on screen. */
    private val _edited = MutableStateFlow<Map<Long, ReviewResponse>>(emptyMap())
    val edited: StateFlow<Map<Long, ReviewResponse>> = _edited.asStateFlow()

    fun markDeleted(id: Long) = _deleted.update { it + id }

    fun markEdited(post: ReviewResponse) {
        // The edit carries the post's current media; an older "media landed" entry mustn't win.
        _media.update { it - post.id }
        _edited.update { it + (post.id to post) }
    }

    fun mediaReady(postId: Long, media: List<MediaResponse>) = _media.update { it + (postId to media) }

    /** Drop all session state (called on logout so nothing carries into the next account). */
    fun clear() {
        _deleted.update { emptySet() }
        _media.update { emptyMap() }
        _edited.update { emptyMap() }
    }
}
