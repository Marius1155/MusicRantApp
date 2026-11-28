package app.musicrant.data.feed

import app.musicrant.data.review.ReviewResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedResponse(
    val items: List<ReviewResponse> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Int? = null,
    val version: Int = 0,
)

/** Reverse-chronological timeline of people you follow. Cursor is the last item's id. */
@Serializable
data class FollowingFeedResponse(
    val items: List<ReviewResponse> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)
