package app.musicrant.feature.compose

import app.musicrant.core.SessionEvent
import app.musicrant.core.SessionEvents
import app.musicrant.core.network.ApiException
import app.musicrant.core.platform.PickedMedia
import app.musicrant.core.platform.beginBackgroundWork
import app.musicrant.core.platform.showSystemNotification
import app.musicrant.core.platform.downscaleJpegAsync
import app.musicrant.core.platform.videoInfo
import app.musicrant.core.platform.writeTempFile
import app.musicrant.core.push.notifyPostFailed
import app.musicrant.data.catalog.CardData
import app.musicrant.data.giphy.GifItem
import app.musicrant.data.media.PreparedVideo
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.SignedVideoUpload
import app.musicrant.data.media.VideoProcessing
import app.musicrant.data.media.VideoProcessingException
import app.musicrant.data.media.VideoStage
import app.musicrant.data.media.sniffContentType
import app.musicrant.data.review.GifRef
import app.musicrant.data.review.MediaResponse
import app.musicrant.data.review.OrderingItemReq
import app.musicrant.data.review.OrderingItemResponse
import app.musicrant.data.review.OrderingObject
import app.musicrant.data.review.PostAuthor
import app.musicrant.data.review.PostMediaIn
import app.musicrant.data.review.PostMediaUploadItem
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.review.ReviewResponse
import app.musicrant.ui.components.localVideoPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// Matches the largest post rendition the server generates.
private const val POST_UPLOAD_MAX = 2048

/** One photo or video of a post, in the order it will show. [key] identifies it while editing. */
sealed interface DraftMedia {
    val key: Long

    class Photo(override val key: Long, val bytes: ByteArray) : DraftMedia
    class Video(override val key: Long, val picked: PickedMedia, val thumb: ByteArray?) : DraftMedia
    /** Already on the post being edited: kept (and possibly moved), nothing to upload. */
    class Existing(override val key: Long, val media: MediaResponse) : DraftMedia
}

/** Everything a post or reply is made of, as the composer had it when Post was pressed. */
class PostDraft(
    val text: String,
    val ordering: List<CardData> = emptyList(),
    val photos: List<PickedMedia> = emptyList(),
    val video: PickedMedia? = null,
    val videoThumb: ByteArray? = null,
    /** The video's early upload, if the composer started one when it was attached. */
    val preparedVideo: PreparedVideo? = null,
    val gif: GifItem? = null,
    /** Set for a reply. */
    val parentId: Long? = null,
    /** Photos and videos in their order (the post composer); supersedes [photos]/[video]. */
    val items: List<DraftMedia> = emptyList(),
    /** Early uploads of [items]' videos, by key. */
    val prepared: Map<Long, PreparedVideo> = emptyMap(),
)

/**
 * One way every post and reply goes up, whatever it carries. The composer closes at once;
 * a "Posting…" copy shows where it will appear (the feed, or the thread for a reply), built
 * from what's on the phone; uploads run in the background and outlive the screen; the real
 * post replaces the copy when it lands. Any failure — a photo refused by the content check, a
 * video that couldn't be processed, no connection — drops the copy and tells the user
 * ([notifyPostFailed]: a banner in the app, a phone notification outside it).
 */
class PostUploader(
    private val reviews: ReviewRepository,
    private val s3: S3Uploader,
    private val videoProcessing: VideoProcessing,
) {
    /** Starts a post video's upload/processing ahead of Post (the composers call this on attach). */
    fun prepareVideo(video: PickedMedia): PreparedVideo =
        videoProcessing.prepare(localVideoPath(video), "post") { size ->
            val signed = reviews.postMediaUploadUrl(listOf(PostMediaUploadItem("video", "video/mp4", size))).items[0]
            SignedVideoUpload(signed.token, signed.uploadUrl, signed.headers, signed.contentType())
        }

    @OptIn(ExperimentalTime::class)
    fun submit(draft: PostDraft, author: PostAuthor?) {
        val tempId = -Clock.System.now().toEpochMilliseconds()
        run(tempId, kind = if (draft.parentId != null) "reply" else "post", local = { localCopy(tempId, draft, author) }) {
            upload(draft)
        }
    }

    /**
     * The same flow for a review: shown as "Posting…" at the top of the feed, created in the
     * background, and a failure is notified. [local] is the review as it will look.
     */
    @OptIn(ExperimentalTime::class)
    fun submitReview(local: (tempId: Long) -> ReviewResponse, create: suspend () -> ReviewResponse) {
        val tempId = -Clock.System.now().toEpochMilliseconds()
        run(tempId, kind = "review", local = { local(tempId) }, create = create)
    }

    private fun run(tempId: Long, kind: String, local: suspend () -> ReviewResponse, create: suspend () -> ReviewResponse) {
        videoProcessing.backgroundScope.launch {
            // Keep going for a while if the app is put away mid-upload (iOS would suspend it);
            // if the OS stops us anyway, say so rather than failing silently.
            val endBackground = beginBackgroundWork {
                // Paused, not lost: it carries on when the app is opened again (and a real
                // failure after that is notified like any other).
                showSystemNotification(
                    "Your $kind is still uploading",
                    "Open MusicRANT to finish sharing it.",
                )
            }
            try {
                SessionEvents.emit(SessionEvent.PostPending(local()))
                val created = create()
                SessionEvents.emit(SessionEvent.PostPendingDone(tempId, created))
                SessionEvents.emit(SessionEvent.PostCreated(created))
            } catch (e: CancellationException) {
                SessionEvents.emit(SessionEvent.PostPendingDone(tempId, null))
                throw e
            } catch (e: Throwable) {
                SessionEvents.emit(SessionEvent.PostPendingDone(tempId, null))
                notifyPostFailed(kind, reasonFor(e))
            } finally {
                endBackground()
            }
        }
    }

    /**
     * Saves an edit in the background (new photos and videos have to go up first): the editor
     * closes at once, the post updates in place when it's saved, and a failure is notified.
     * [mediaChanged] false keeps the post's media exactly as it was (a text-only edit).
     */
    fun submitEdit(postId: Long, d: PostDraft, mediaChanged: Boolean) {
        videoProcessing.backgroundScope.launch {
            val endBackground = beginBackgroundWork {
                showSystemNotification("Your edit is still uploading", "Open MusicRANT to finish saving it.")
            }
            try {
                val edited = when {
                    !mediaChanged -> reviews.editPost(postId, d.text.trim())
                    d.gif != null -> reviews.editPost(postId, d.text.trim(), gif = GifRef(d.gif.url, d.gif.width, d.gif.height))
                    else -> reviews.editPost(postId, d.text.trim(), media = resolveItems(d.items, d.prepared))
                }
                app.musicrant.ui.components.PostMutations.markEdited(edited)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                notifyPostFailed("edit", reasonFor(e))
            } finally {
                endBackground()
            }
        }
    }

    /** Uploads the new pieces of [items] and returns them all, in order, as the server takes them. */
    private suspend fun resolveItems(items: List<DraftMedia>, prepared: Map<Long, PreparedVideo>): List<PostMediaIn> = coroutineScope {
        // Videos keep processing while the photos go up.
        val videoJobs = items.filterIsInstance<DraftMedia.Video>().associate { v ->
            v.key to async {
                val p = prepared[v.key]?.takeIf { it.stage.value != VideoStage.Failed } ?: prepareVideo(v.picked)
                p.await().id
            }
        }
        val photos = items.filterIsInstance<DraftMedia.Photo>()
        val photoTokens = if (photos.isEmpty()) emptyMap() else {
            val scaled = photos.map { downscaleJpegAsync(it.bytes, POST_UPLOAD_MAX) }
            val signed = reviews.postMediaUploadUrl(
                scaled.map { PostMediaUploadItem("image", sniffContentType(it), it.size) },
            ).items
            scaled.forEachIndexed { i, bytes ->
                s3.upload(signed[i].uploadUrl, signed[i].headers, signed[i].contentType(), bytes)
            }
            photos.mapIndexed { i, p -> p.key to signed[i].token }.toMap()
        }
        items.map { m ->
            when (m) {
                is DraftMedia.Photo -> PostMediaIn(photo = photoTokens.getValue(m.key))
                is DraftMedia.Video -> PostMediaIn(videoJob = videoJobs.getValue(m.key).await())
                is DraftMedia.Existing -> PostMediaIn(
                    keep = m.media.id ?: throw ApiException(409, "This post's media can't be changed right now."),
                )
            }
        }
    }

    private suspend fun upload(d: PostDraft): ReviewResponse {
        if (d.items.isNotEmpty()) {
            val media = resolveItems(d.items, d.prepared)
            // Only photos, or one video, go the way every server version understands.
            return reviews.createPost(
                text = d.text,
                ordering = null,
                parentId = d.parentId,
                photos = media.map { it.photo }.takeIf { l -> l.all { it != null } }?.filterNotNull(),
                videoJob = media.singleOrNull()?.videoJob,
                media = media.takeIf { l -> l.any { it.photo == null } && !(l.size == 1 && l[0].videoJob != null) },
            )
        }
        var photoTokens: List<String>? = null
        var videoJob: Long? = null
        var gif: GifRef? = null
        when {
            d.photos.isNotEmpty() -> {
                // Bound what crosses the network: the largest rendition served is 2048.
                val scaled = d.photos.map { downscaleJpegAsync(it.bytes, POST_UPLOAD_MAX) }
                val signed = reviews.postMediaUploadUrl(
                    scaled.map { PostMediaUploadItem("image", sniffContentType(it), it.size) },
                ).items
                scaled.forEachIndexed { i, bytes ->
                    s3.upload(signed[i].uploadUrl, signed[i].headers, signed[i].contentType(), bytes)
                }
                photoTokens = signed.map { it.token }
            }
            d.video != null -> {
                // Usually already uploaded and processed while the caption was being typed; a
                // failed early attempt is simply started again.
                val prepared = d.preparedVideo?.takeIf { it.stage.value != VideoStage.Failed } ?: prepareVideo(d.video)
                videoJob = prepared.await().id
            }
            d.gif != null -> gif = GifRef(d.gif.url, d.gif.width, d.gif.height)
        }
        return reviews.createPost(
            text = d.text,
            ordering = d.ordering.map { OrderingItemReq(it.contentType, it.id) },
            parentId = d.parentId,
            photos = photoTokens,
            gif = gif,
            videoJob = videoJob,
        )
    }

    /** The post as it will look, from what's on the phone (a negative id marks it pending). */
    @OptIn(ExperimentalTime::class)
    private suspend fun localCopy(tempId: Long, d: PostDraft, author: PostAuthor?): ReviewResponse {
        val media = when {
            d.items.isNotEmpty() -> d.items.map { m ->
                when (m) {
                    is DraftMedia.Photo -> MediaResponse("image", "file://" + writeTempFile(m.bytes, "jpg"))
                    is DraftMedia.Video -> {
                        val path = localVideoPath(m.picked)
                        val info = videoInfo(path)
                        MediaResponse("video", path, info?.width ?: 0, info?.height ?: 0, m.thumb?.let { "file://" + writeTempFile(it, "jpg") })
                    }
                    is DraftMedia.Existing -> m.media
                }
            }
            d.photos.isNotEmpty() -> d.photos.map { MediaResponse("image", "file://" + writeTempFile(it.bytes, "jpg")) }
            d.video != null -> {
                val path = localVideoPath(d.video)
                val info = videoInfo(path)
                val poster = d.videoThumb?.let { "file://" + writeTempFile(it, "jpg") }
                listOf(MediaResponse("video", path, info?.width ?: 0, info?.height ?: 0, poster))
            }
            d.gif != null -> listOf(MediaResponse("gif", d.gif.url, d.gif.width, d.gif.height))
            else -> emptyList()
        }
        val ordering = d.ordering.mapIndexed { i, c ->
            OrderingItemResponse(
                position = i + 1, contentType = c.contentType, objectId = c.id,
                `object` = OrderingObject(title = c.title, image = c.imageUrl, projectId = c.projectId, colors = c.colors),
            )
        }.takeIf { it.isNotEmpty() }
        val now = Clock.System.now().toString()
        return ReviewResponse(
            id = tempId, userId = author?.id ?: 0, author = author,
            kind = if (d.parentId != null) "reply" else "post",
            text = d.text.trim(), parentId = d.parentId,
            dateCreated = now, dateUpdated = now, media = media, ordering = ordering,
        )
    }

    private fun reasonFor(e: Throwable): String = when (e) {
        // The server's own words: e.g. a photo refused by the content check, text too long.
        is ApiException -> e.message ?: "The server refused it."
        is VideoProcessingException -> e.message ?: "The video couldn't be processed."
        else -> "It couldn't be uploaded. Check your connection and try again."
    }
}
