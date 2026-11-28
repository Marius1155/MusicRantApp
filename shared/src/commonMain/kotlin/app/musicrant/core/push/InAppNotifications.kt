package app.musicrant.core.push

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Where tapping a banner goes. */
sealed interface BannerTarget {
    data class Conversation(val id: Long) : BannerTarget
    data class Post(val id: Long) : BannerTarget
    data class Profile(val userId: Long) : BannerTarget
    data object Activity : BannerTarget
    /** Staff notices (D9): the admin Contributors screen. */
    data object AdminContributors : BannerTarget
}

/** One in-app notification banner. [key] identifies the event so a duplicate is dropped. */
data class InAppBanner(
    val title: String,
    val body: String,
    val picture: String?,
    val target: BannerTarget,
    val key: String,
)

/**
 * Banners shown at the top of the app while it's open. Two sources feed it: live events from
 * the socket (messages, likes, replies...) and any push that arrives while the app is in the
 * foreground, which the platform code hands here instead of showing a system notification.
 */
object InAppNotifications {
    private val _banners = MutableSharedFlow<InAppBanner>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val banners: SharedFlow<InAppBanner> = _banners.asSharedFlow()

    fun show(banner: InAppBanner) {
        _banners.tryEmit(banner)
    }

    /** A push that arrived in the foreground (same data payload the server sends to FCM). */
    fun fromPush(title: String, body: String, data: Map<String, String>) {
        val conversationId = data["conversation_id"]?.toLongOrNull()
        val reviewId = data["target_review_id"]?.toLongOrNull()
        val target = when {
            data["type"] == "message" && conversationId != null -> BannerTarget.Conversation(conversationId)
            data["type"] == "post_removed" -> BannerTarget.Activity
            data["type"] == "contributor_review" || data["type"] == "quota_warning" -> BannerTarget.AdminContributors
            reviewId != null -> BannerTarget.Post(reviewId)
            else -> BannerTarget.Activity
        }
        show(InAppBanner(title, body, null, target, key = "push:${data["type"]}:${conversationId ?: reviewId}:$body"))
    }
}
