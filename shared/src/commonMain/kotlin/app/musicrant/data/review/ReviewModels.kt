package app.musicrant.data.review

import app.musicrant.data.catalog.ArtistRef
import app.musicrant.data.catalog.Colors12
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MediaResponse(
    val kind: String,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
    /** Video only, and null until the transcode finishes. */
    @SerialName("poster_url") val posterUrl: String? = null,
    /** Lets an edit keep (and reorder) this piece; null on copies built on the phone. */
    val id: Long? = null,
)

/** The author of a post/review, embedded so cards render without a second lookup. */
@Serializable
data class PostAuthor(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_picture") val profilePicture: String? = null,
    // "free" | "basic" (LOUD) | "pro" (DEAFENING)
    @SerialName("subscription_tier") val subscriptionTier: String = "free",
    @SerialName("is_founder") val isFounder: Boolean = false,
    // Effective theme: custom palette if DEAFENING + set, else the app palette.
    val colors: Colors12? = null,
)

/** Why a post surfaced in the feed: a network account whose like pulled it in ("Liked by X").
 * Only set for feed items from the network-likes bucket. */
@Serializable
data class FeedLiker(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("others_count") val othersCount: Int = 0,
)

/** The resolved card an ordering item points at. */
@Serializable
data class OrderingObject(
    val title: String,
    val image: String? = null,
    val artists: List<ArtistRef> = emptyList(),
    // For songs (no detail view of their own): the project to open when tapped.
    @SerialName("project_id") val projectId: Long? = null,
    /** The object's own palette, so cards referencing it can be tinted with its colors. */
    val colors: Colors12? = null,
)

@Serializable
data class SubReviewResponse(
    val topic: String,
    val stars: Double,
    val text: String = "",
    val position: Int = 0,
)

@Serializable
data class OrderingItemResponse(
    val position: Int,
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val description: String = "",
    val `object`: OrderingObject? = null,
)

@Serializable
data class MentionOut(
    @SerialName("user_id") val userId: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    val offset: Int = 0,
    val length: Int = 0,
)

@Serializable
data class ReviewResponse(
    val id: Long,
    @SerialName("user_id") val userId: Long,
    val author: PostAuthor? = null,
    val kind: String, // review | post | reply | repost
    val stars: Double? = null,
    val title: String = "",
    val text: String = "",
    @SerialName("content_type") val contentType: String? = null,
    @SerialName("object_id") val objectId: Long? = null,
    @SerialName("reviewed_object") val reviewedObject: OrderingObject? = null,
    @SerialName("parent_id") val parentId: Long? = null,
    @SerialName("root_id") val rootId: Long? = null,
    @SerialName("repost_of_id") val repostOfId: Long? = null,
    @SerialName("is_latest") val isLatest: Boolean = true,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    /** This author's live reviews of the same object, itself included (>1 = re-reviewed). */
    @SerialName("versions_count") val versionsCount: Int = 1,
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("comments_count") val commentsCount: Int = 0,
    @SerialName("reposts_count") val repostsCount: Int = 0,
    @SerialName("bookmarks_count") val bookmarksCount: Int = 0,
    @SerialName("date_created") val dateCreated: String,
    @SerialName("date_updated") val dateUpdated: String,
    val media: List<MediaResponse> = emptyList(),
    val ordering: List<OrderingItemResponse>? = null,
    val subreviews: List<SubReviewResponse> = emptyList(),
    val mentions: List<MentionOut> = emptyList(),
    @SerialName("repost_of") val repostOf: ReviewResponse? = null,
    val parent: ReviewResponse? = null,
    @SerialName("liked_by") val likedBy: FeedLiker? = null,
    // viewer-relative interaction state (false when logged out)
    val liked: Boolean = false,
    val reposted: Boolean = false,
    val bookmarked: Boolean = false,
    // the author replied under it themselves (a self-thread) -> "Show this thread"
    @SerialName("author_replied") val authorReplied: Boolean = false,
)

/** GET /reviews/{id}/history: every live version of one author's review of one object, newest first. */
@Serializable
data class ReviewHistoryResponse(val items: List<ReviewResponse> = emptyList())

/** GET /objects/{ct}/{id}/my-review. */
@Serializable
data class MyReviewResponse(
    val review: ReviewResponse? = null,
    @SerialName("versions_count") val versionsCount: Int = 0,
    /** No current review, or DEAFENING (which may re-review). */
    @SerialName("can_review") val canReview: Boolean = true,
    @SerialName("can_rereview") val canRereview: Boolean = false,
)

/** PATCH /posts/{id}. Mentions are left as they are (the server keeps them when omitted). */
@Serializable
data class EditPostRequest(
    val text: String,
    /** Replaces all the post's media, in this order ([] removes it); null leaves it as is. */
    val media: List<PostMediaIn>? = null,
    val gif: GifRef? = null,
)

/** One piece of a post's media: a new photo (upload token), a finished video job, or (edits) a piece to keep. */
@Serializable
data class PostMediaIn(
    val photo: String? = null,
    @SerialName("video_job") val videoJob: Long? = null,
    val keep: Long? = null,
)

/** PATCH /reviews/{id}, text-only: stars and category ratings stay as posted. */
@Serializable
data class EditReviewRequest(val title: String? = null, val text: String? = null)

@Serializable
data class ObjectReviewsResponse(
    val items: List<ReviewResponse> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Int? = null,
)

@Serializable
data class SubReviewItem(
    val topic: String,
    val stars: Double,
    val text: String = "",
)

/** Mirrors CreateReviewRequest. song_ranking/subreviews/mentions stay null for a basic review. */
@Serializable
data class CreateReviewRequest(
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val stars: Double,
    val title: String = "",
    val text: String = "",
    val subreviews: List<SubReviewItem>? = null,
    @SerialName("song_ranking") val songRanking: List<Long>? = null,
)

@Serializable
data class SongRankingEntry(
    val position: Int,
    @SerialName("song_id") val songId: Long,
    val title: String,
)

/** Prepopulated, not-yet-saved song ranking scaffold for a project review. */
@Serializable
data class SongRankingResponse(
    @SerialName("project_id") val projectId: Long,
    val items: List<SongRankingEntry> = emptyList(),
)

@Serializable
data class OrderingItemReq(
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val description: String = "",
)

@Serializable
data class BookmarkRequest(@SerialName("category_ids") val categoryIds: List<Long>? = null)

@Serializable
data class GifRef(val url: String, val width: Int, val height: Int)

/** Mirrors CreatePostRequest (text + ordering XOR media; reply when parentId set). */
@Serializable
data class CreatePostRequest(
    val text: String = "",
    @SerialName("parent_id") val parentId: Long? = null,
    val ordering: List<OrderingItemReq>? = null,
    val photos: List<String>? = null, // upload tokens
    val video: String? = null,        // upload token (legacy: transcoded after posting)
    @SerialName("video_job") val videoJob: Long? = null, // a finished /videos job
    val gif: GifRef? = null,
    /** Photos and videos mixed, in order (needs the server that understands it). */
    val media: List<PostMediaIn>? = null,
)

@Serializable
data class PostMediaUploadItem(
    val kind: String, // "image" | "video"
    @SerialName("content_type") val contentType: String = "image/jpeg",
    val size: Int = 1,
)

@Serializable
data class PostMediaUploadRequest(val items: List<PostMediaUploadItem>)

@Serializable
data class SignedUpload(
    val token: String,
    val kind: String,
    @SerialName("upload_url") val uploadUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    @SerialName("expires_in") val expiresIn: Int = 0,
) {
    fun contentType(): String =
        headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: "application/octet-stream"
}


@Serializable
data class PostMediaUploadResponse(val items: List<SignedUpload> = emptyList())

@Serializable
data class ReplyItem(
    val reply: ReviewResponse,
    @SerialName("op_reply") val opReply: ReviewResponse? = null,
)

@Serializable
data class RepliesResponse(
    val items: List<ReplyItem> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Int? = null,
)

@Serializable
data class ReportRequest(
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val reason: String,
)
