package app.musicrant.data.notification

import app.musicrant.core.offline.OfflineCache
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationActor(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_picture") val profilePicture: String? = null,
) {
    val name: String get() = displayName?.takeIf { it.isNotBlank() } ?: username
}

@Serializable
data class NotificationResponse(
    val id: Long,
    // The API sends the enum name (LIKE, REPLY...); everything here matches on lowercase.
    @SerialName("type") private val rawType: String,
    @SerialName("target_review_id") val targetReviewId: Long? = null,
    val count: Int = 1,
    @SerialName("recent_actor_ids") val recentActorIds: List<Long> = emptyList(),
    val actors: List<NotificationActor> = emptyList(),
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
) {
    /** like | reply | repost | follow | mention */
    val type: String get() = rawType.lowercase()
}

@Serializable
data class NotificationFeedResponse(
    val items: List<NotificationResponse> = emptyList(),
    val total: Int = 0,
    val limit: Int = 20,
    val offset: Int = 0,
)

@Serializable
data class UnreadCountResponse(val unread: Int = 0)

@Serializable
data class MarkReadRequest(val ids: List<Long>? = null)

class NotificationApi(private val client: HttpClient) {
    suspend fun list(offset: Int = 0, limit: Int = 30): NotificationFeedResponse =
        client.get("/notifications") { parameter("offset", offset); parameter("limit", limit) }.body()

    suspend fun unreadCount(): UnreadCountResponse = client.get("/notifications/unread-count").body()

    suspend fun markRead(ids: List<Long>? = null) {
        client.post("/notifications/read") { setBody(MarkReadRequest(ids)) }
    }
}

class NotificationRepository(private val api: NotificationApi, private val cache: OfflineCache) {
    suspend fun list(offset: Int = 0): NotificationFeedResponse =
        if (offset == 0) cache.load("notifications", NotificationFeedResponse.serializer()) { api.list(0) }
        else api.list(offset)
    suspend fun unreadCount(): Int = api.unreadCount().unread
    suspend fun markAllRead() = api.markRead(null)
}
