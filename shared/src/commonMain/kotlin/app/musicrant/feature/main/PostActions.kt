package app.musicrant.feature.main

import app.musicrant.data.review.ReviewRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Fire-and-forget post interactions shared by feed / thread / reviews list. The UI toggles
 * optimistically; these just push the change to the server and swallow failures.
 */
class PostActions(
    private val repo: ReviewRepository,
    private val scope: CoroutineScope,
) {
    fun like(id: Long, liked: Boolean) = scope.launch { runCatching { repo.setLiked(id, liked) } }.let {}
    fun bookmark(id: Long, on: Boolean) = scope.launch { runCatching { repo.setBookmarked(id, on) } }.let {}
    fun repost(id: Long, on: Boolean) = scope.launch {
        runCatching { if (on) repo.repost(id) else repo.unrepost(id) }
    }.let {}
    fun report(id: Long, reason: String) = scope.launch { runCatching { repo.report("reviews", id, reason) } }.let {}

    /** Report any catalog object (albums, songs, videos…), not just posts. */
    fun reportObject(contentType: String, objectId: Long, reason: String) =
        scope.launch { runCatching { repo.report(contentType, objectId, reason) } }.let {}
    fun delete(id: Long) = scope.launch { runCatching { repo.delete(id) } }.let {}
}
