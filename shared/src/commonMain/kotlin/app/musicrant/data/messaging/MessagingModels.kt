package app.musicrant.data.messaging

import app.musicrant.data.catalog.ArtistSummary
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.ColorsHolder
import app.musicrant.data.catalog.CoverRef
import app.musicrant.data.catalog.EventSeriesSummary
import app.musicrant.data.catalog.EventSummary
import app.musicrant.data.catalog.MusicVideoSummary
import app.musicrant.data.catalog.PerformanceSummary
import app.musicrant.data.catalog.ProjectSummary
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.catalog.toCard
import kotlinx.serialization.SerialName
import kotlinx.serialization.Transient
import kotlinx.serialization.Serializable

@Serializable
data class UserMini(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_picture") val profilePicture: String? = null,
)

@Serializable
data class ReactionOut(
    @SerialName("user_id") val userId: Long,
    val emoji: String,
)

@Serializable
data class ReplyPreview(
    val id: Long,
    @SerialName("sender_id") val senderId: Long? = null,
    val type: String,
    val text: String? = null,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
)

@Serializable
data class SharedReviewPreview(
    val id: Long,
    val kind: String,
    val stars: Double? = null,
    val text: String = "",
    @SerialName("content_type") val contentType: String? = null,
    @SerialName("object_id") val objectId: Long? = null,
    val author: UserMini? = null,
)

/** Compact preview of a shared entity. Only the relevant fields are modeled; the rest of the
 * catalog summary payloads are ignored (ignoreUnknownKeys). */
@Serializable
data class SharedEntity(
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val available: Boolean = true,
    val user: UserMini? = null,
    val review: SharedReviewPreview? = null,
    val song: SongSummary? = null,
    val project: ProjectSummary? = null,
    val artist: ArtistSummary? = null,
    @SerialName("music_video") val musicVideo: MusicVideoSummary? = null,
    val performance: PerformanceSummary? = null,
    val event: EventSummary? = null,
    @SerialName("event_series") val eventSeries: EventSeriesSummary? = null,
    val cover: CoverRef? = null,
) {
    /** The catalog object as a card, when this share is one (null for posts and profiles). */
    fun card(): CardData? =
        song?.toCard() ?: project?.toCard() ?: artist?.toCard() ?: musicVideo?.toCard()
            ?: performance?.toCard() ?: event?.toCard() ?: eventSeries?.toCard() ?: cover?.toCard()
}

@Serializable
data class MessageResponse(
    val id: Long,
    @SerialName("conversation_id") val conversationId: Long,
    @SerialName("sender_id") val senderId: Long? = null,
    val type: String,
    val text: String? = null,
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val time: String,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("replying_to_id") val replyingToId: Long? = null,
    @SerialName("reply_preview") val replyPreview: ReplyPreview? = null,
    val shared: SharedEntity? = null,
    @SerialName("client_msg_id") val clientMsgId: String? = null,
    val reactions: List<ReactionOut> = emptyList(),
    /** Sent on from another conversation. */
    val forwarded: Boolean = false,
    /** Set on SYSTEM messages: a group event ("Ana added Bob"). */
    val system: SystemEvent? = null,
    /** View-once (1) / view-twice (2) photo or video; null = kept in the chat. */
    @SerialName("view_limit") val viewLimit: Int? = null,
    /** Recipient user id (as a string) -> times they've opened it. */
    val views: Map<String, Int> = emptyMap(),

    // Client-only, never sent or parsed: an optimistic message shown while it is still being
    // uploaded, so a photo appears the moment you hit send rather than seconds later.
    @Transient val pending: Boolean = false,
    @Transient val failed: Boolean = false,
    @Transient val localPreview: ByteArray? = null,
    /** A video being sent: the file on this phone, so the sender can play it right away. */
    @Transient val localVideoPath: String? = null,
)

@Serializable
data class MessageHistoryResponse(
    val items: List<MessageResponse> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

@Serializable
data class ConversationSummary(
    val id: Long,
    @SerialName("is_group") val isGroup: Boolean = false,
    val name: String? = null,
    val picture: String? = null,
    @SerialName("other_user") val otherUser: UserMini? = null,
    @SerialName("member_count") val memberCount: Int? = null,
    @SerialName("latest_message_id") val latestMessageId: Long? = null,
    @SerialName("latest_message_text") val latestMessageText: String = "",
    @SerialName("latest_message_sender_id") val latestMessageSenderId: Long? = null,
    @SerialName("latest_message_time") val latestMessageTime: String? = null,
    @SerialName("last_activity_at") val lastActivityAt: String? = null,
    @SerialName("unread_count") val unreadCount: Int = 0,
    val muted: Boolean = false,
    @SerialName("muted_until") val mutedUntil: String? = null,
    val accepted: Boolean = true,
    val role: String = "member",
    // 12 adaptive colors (DM = other user's palette, group = picture palette)
    @SerialName("primary_color_light") override val primaryLight: String = "",
    @SerialName("primary_color_dark") override val primaryDark: String = "",
    @SerialName("secondary_color_light") override val secondaryLight: String = "",
    @SerialName("secondary_color_dark") override val secondaryDark: String = "",
    @SerialName("primary_color_light_text") override val primaryLightText: String = "",
    @SerialName("primary_color_light_star") override val primaryLightStar: String = "",
    @SerialName("primary_color_dark_text") override val primaryDarkText: String = "",
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String = "",
    @SerialName("secondary_color_light_text") override val secondaryLightText: String = "",
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String = "",
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String = "",
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String = "",
) : ColorsHolder {
    /** A display title: group name, or the other user's name for a DM. */
    val title: String get() = name ?: otherUser?.displayName?.takeIf { it.isNotBlank() } ?: otherUser?.username ?: "Conversation"
}

@Serializable
data class MuteRequest(val minutes: Int? = null)

@Serializable
data class ConversationsResponse(
    val items: List<ConversationSummary> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class ParticipantOut(
    val user: UserMini,
    val role: String = "member",
    val accepted: Boolean = true,
    @SerialName("last_read_message_id") val lastReadMessageId: Long? = null,
    @SerialName("last_delivered_message_id") val lastDeliveredMessageId: Long? = null,
)

@Serializable
data class ConversationDetail(
    val id: Long,
    @SerialName("is_group") val isGroup: Boolean = false,
    val name: String? = null,
    val picture: String? = null,
    @SerialName("other_user") val otherUser: UserMini? = null,
    @SerialName("member_count") val memberCount: Int? = null,
    @SerialName("latest_message_id") val latestMessageId: Long? = null,
    @SerialName("latest_message_text") val latestMessageText: String = "",
    @SerialName("latest_message_sender_id") val latestMessageSenderId: Long? = null,
    @SerialName("latest_message_time") val latestMessageTime: String? = null,
    @SerialName("last_activity_at") val lastActivityAt: String? = null,
    @SerialName("unread_count") val unreadCount: Int = 0,
    val muted: Boolean = false,
    @SerialName("muted_until") val mutedUntil: String? = null,
    val accepted: Boolean = true,
    val role: String = "member",
    @SerialName("primary_color_light") override val primaryLight: String = "",
    @SerialName("primary_color_dark") override val primaryDark: String = "",
    @SerialName("secondary_color_light") override val secondaryLight: String = "",
    @SerialName("secondary_color_dark") override val secondaryDark: String = "",
    @SerialName("primary_color_light_text") override val primaryLightText: String = "",
    @SerialName("primary_color_light_star") override val primaryLightStar: String = "",
    @SerialName("primary_color_dark_text") override val primaryDarkText: String = "",
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String = "",
    @SerialName("secondary_color_light_text") override val secondaryLightText: String = "",
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String = "",
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String = "",
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String = "",
    val participants: List<ParticipantOut> = emptyList(),
) : ColorsHolder {
    val title: String get() = name ?: otherUser?.displayName?.takeIf { it.isNotBlank() } ?: otherUser?.username ?: "Conversation"
}

// Requests

@Serializable
data class StartDMRequest(@SerialName("user_id") val userId: Long)

@Serializable
data class CreateGroupRequest(val name: String, @SerialName("member_ids") val memberIds: List<Long>)

@Serializable
data class SendMessageRequest(
    val type: String = "TEXT",
    val text: String? = null,
    @SerialName("media_token") val mediaToken: String? = null,
    /** VIDEO: a finished job from /videos (the clip is already playable). */
    @SerialName("video_job") val videoJob: Long? = null,
    @SerialName("gif_url") val gifUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("replying_to_id") val replyingToId: Long? = null,
    @SerialName("client_msg_id") val clientMsgId: String? = null,
    /** Content hash, so the server can point at bytes it already stores. */
    val sha256: String? = null,
    /** 1 = view once, 2 = view twice, null = keep in chat (camera photos/videos only). */
    @SerialName("view_limit") val viewLimit: Int? = null,
)

/** One opening of a view-limited photo/video (POST /messages/{id}/view). */
@Serializable
data class ViewMediaResponse(
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    val type: String,
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("views_left") val viewsLeft: Int = 0,
)

@Serializable
data class EditMessageRequest(val text: String)

@Serializable
data class ReactionRequest(val emoji: String)

@Serializable
data class AddMembersRequest(@SerialName("user_ids") val userIds: List<Long>)

@Serializable
data class UpdateGroupRequest(val name: String? = null)

@Serializable
data class MarkReadRequest(@SerialName("up_to_message_id") val upToMessageId: Long)

/** Where the client PUTs a DM photo/video, and the token it confirms with. */
@Serializable
data class MessageUploadResponse(
    @SerialName("media_token") val mediaToken: String,
    @SerialName("upload_url") val uploadUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    @SerialName("expires_in") val expiresIn: Int = 0,
    /** The sender already had these bytes stored: skip the PUT and confirm straight away. */
    val deduped: Boolean = false,
) {
    fun contentType(): String =
        headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: "application/octet-stream"
}

@Serializable
data class MediaUploadRequest(
    val kind: String, // "image" | "video"
    @SerialName("content_type") val contentType: String = "image/jpeg",
    val size: Int = 1,
    /** Lets the server skip the upload when this sender already stored these exact bytes. */
    val sha256: String? = null,
)

@Serializable
data class ForwardRequest(
    @SerialName("conversation_ids") val conversationIds: List<Long>,
    val text: String? = null,
)

@Serializable
data class ForwardManyRequest(
    @SerialName("message_ids") val messageIds: List<Long>,
    @SerialName("conversation_ids") val conversationIds: List<Long>,
    val text: String? = null,
)

@Serializable
data class ShareRequest(
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    @SerialName("conversation_ids") val conversationIds: List<Long>,
    val text: String? = null,
)

@Serializable
data class ShareResult(
    @SerialName("conversation_id") val conversationId: Long,
    @SerialName("message_id") val messageId: Long,
)

@Serializable
data class ShareResponse(val results: List<ShareResult> = emptyList())


@Serializable
data class SharedLink(
    @SerialName("message_id") val messageId: Long,
    @SerialName("sender_id") val senderId: Long? = null,
    val url: String,
    val time: String,
)

@Serializable
data class LinksResponse(
    val items: List<SharedLink> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

/** A group event line, as the server records it (names captured at the time). */
@Serializable
data class SystemEvent(
    val action: String,
    @SerialName("actor_id") val actorId: Long? = null,
    @SerialName("actor_name") val actorName: String = "",
    @SerialName("target_ids") val targetIds: List<Long> = emptyList(),
    @SerialName("target_names") val targetNames: List<String> = emptyList(),
    val name: String? = null,
) {
    /** The line, from [viewerId]'s point of view ("You added Bob", "Ana added you"). */
    fun text(viewerId: Long): String {
        val actor = if (actorId == viewerId) "You" else actorName.ifBlank { "Someone" }
        val names = targetIds.zip(targetNames).map { (id, n) -> if (id == viewerId) "you" else n }
            .ifEmpty { targetNames }
        val targets = when {
            names.isEmpty() -> "someone"
            names.size == 1 -> names[0]
            names.size <= 3 -> names.dropLast(1).joinToString(", ") + " and " + names.last()
            else -> "${names[0]}, ${names[1]} and ${names.size - 2} others"
        }
        return when (action) {
            "created" -> "$actor created the group" + (name?.let { " \"$it\"" } ?: "")
            "added" -> "$actor added $targets"
            "invited" -> "$actor invited $targets"
            "joined" -> "$actor joined"
            "left" -> "$actor left"
            "removed" -> "$actor removed $targets"
            "promoted" -> "$actor made $targets an admin"
            "demoted" -> "$actor removed $targets as admin"
            "became_admin" -> if (actorId == viewerId) "You're now an admin" else "$actor is now an admin"
            "renamed" -> "$actor renamed the group to \"${name.orEmpty()}\""
            "photo_changed" -> "$actor changed the group photo"
            "photo_removed" -> "$actor removed the group photo"
            else -> "$actor updated the group"
        }
    }
}
