package app.musicrant.data.admin

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Queue depths for the admin home screen. */
@Serializable
data class AdminOverview(
    @SerialName("pending_covers") val pendingCovers: Int = 0,
    @SerialName("pending_moderation_reports") val pendingModerationReports: Int = 0,
    @SerialName("pending_data_reports") val pendingDataReports: Int = 0,
    @SerialName("pending_song_merges") val pendingSongMerges: Int = 0,
    @SerialName("suspended_users") val suspendedUsers: Int = 0,
    @SerialName("comped_users") val compedUsers: Int = 0,
    @SerialName("pending_contributors") val pendingContributors: Int = 0,
)

/** How a user came by their premium tier. Mirrors the server's premium_source values. */
object PremiumSource {
    const val NONE = "none"
    const val TRIAL = "trial"
    const val ADMIN_FREE = "admin_free"
    const val FOUNDER_RATE = "founder_rate"
    const val PAID_DISCOUNT = "paid_discount"
    const val PAID_FULL = "paid_full"

    /** True when the tier costs the user nothing because an admin gave it to them. */
    fun isComp(source: String) = source == ADMIN_FREE
}

@Serializable
data class AdminUser(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    val email: String = "",
    @SerialName("profile_picture") val profilePicture: String? = null,
    val role: String = "user",
    @SerialName("created_at") val createdAt: String,

    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("suspended_until") val suspendedUntil: String? = null,
    @SerialName("suspended_at") val suspendedAt: String? = null,
    @SerialName("suspension_reason") val suspensionReason: String? = null,
    @SerialName("suspended_by_id") val suspendedById: Long? = null,
    @SerialName("suspended_by_username") val suspendedByUsername: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("closed_reason") val closedReason: String? = null,

    @SerialName("subscription_tier") val subscriptionTier: String = "free",
    @SerialName("subscription_status") val subscriptionStatus: String = "none",
    @SerialName("subscription_expires_at") val subscriptionExpiresAt: String? = null,
    @SerialName("is_founder") val isFounder: Boolean = false,
    @SerialName("premium_source") val premiumSource: String = PremiumSource.NONE,
    @SerialName("premium_source_label") val premiumSourceLabel: String = "Free",
    @SerialName("comped_by_id") val compedById: Long? = null,
    @SerialName("comped_by_username") val compedByUsername: String? = null,
    @SerialName("comped_at") val compedAt: String? = null,
    @SerialName("comp_reason") val compReason: String? = null,
    @SerialName("last_purchase_price") val lastPurchasePrice: Double? = null,
    @SerialName("last_purchase_currency") val lastPurchaseCurrency: String? = null,
    @SerialName("purchase_offer_code") val purchaseOfferCode: String? = null,

    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
) {
    val isClosed: Boolean get() = deletedAt != null
    val isStaff: Boolean get() = role == "admin" || role == "superuser"
    /** A comp with no end date: theirs until an admin takes it away. */
    val hasLifetimeComp: Boolean
        get() = premiumSource == PremiumSource.ADMIN_FREE && subscriptionExpiresAt == null
}

@Serializable
data class AdminUserPage(
    val items: List<AdminUser> = emptyList(),
    val total: Int = 0,
    val limit: Int = 25,
    val offset: Int = 0,
)

/** Suspension lengths the server accepts, with the labels the picker shows. */
object SuspensionDurations {
    val OPTIONS = listOf(
        "24h" to "24 hours",
        "3d" to "3 days",
        "7d" to "7 days",
        "30d" to "30 days",
        "permanent" to "Permanent",
    )
}

@Serializable
data class SuspendRequest(val duration: String, val reason: String? = null)

@Serializable
data class CloseAccountRequest(val reason: String? = null)

@Serializable
data class RoleChangeRequest(val role: String)

/** Admin grant of free premium. lifetime=true means it never expires on its own. */
@Serializable
data class CompGrantRequest(
    val tier: String = "pro",
    val lifetime: Boolean = false,
    @SerialName("expires_at") val expiresAt: String? = null,
    val reason: String? = null,
)

@Serializable
data class AdminReport(
    val id: Long,
    @SerialName("content_type") val contentType: String,
    @SerialName("object_id") val objectId: Long,
    val reason: String = "",
    val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String,
    @SerialName("resolved_at") val resolvedAt: String? = null,
    @SerialName("resolved_by_id") val resolvedById: Long? = null,

    @SerialName("reporter_id") val reporterId: Long,
    @SerialName("reporter_username") val reporterUsername: String? = null,
    @SerialName("target_user_id") val targetUserId: Long? = null,
    @SerialName("target_username") val targetUsername: String? = null,
    @SerialName("target_preview") val targetPreview: String? = null,
    @SerialName("report_count") val reportCount: Int = 1,
    val category: String = "moderation",
) {
    /** Data reports have no automated fix; resolving one only records the decision. */
    val isDataReport: Boolean get() = category == "data"
}

@Serializable
data class AdminReportPage(
    val items: List<AdminReport> = emptyList(),
    val total: Int = 0,
    val limit: Int = 50,
    val offset: Int = 0,
)

@Serializable
data class AdminCover(
    val id: Long,
    @SerialName("object_id") val objectId: Long,
    val image: String,
    val status: String = "PENDING",
    val position: Int = 0,
    @SerialName("project_title") val projectTitle: String? = null,
    @SerialName("project_artist") val projectArtist: String? = null,
    @SerialName("current_image") val currentImage: String? = null,
    @SerialName("added_by_id") val addedById: Long? = null,
    @SerialName("added_by_username") val addedByUsername: String? = null,
)

@Serializable
data class AdminCoverPage(
    val items: List<AdminCover> = emptyList(),
    val total: Int = 0,
    val limit: Int = 50,
    val offset: Int = 0,
)

@Serializable
data class ReplaceCoverRequest(val token: String)

@Serializable
data class AdminAction(
    val id: Long,
    @SerialName("admin_id") val adminId: Long? = null,
    @SerialName("admin_username") val adminUsername: String? = null,
    val action: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: Long,
    val detail: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class AdminActionPage(
    val items: List<AdminAction> = emptyList(),
    val total: Int = 0,
    val limit: Int = 50,
    val offset: Int = 0,
)

/** Someone in the contributor lists (D9): passed today's video limit, or approved past it. */
@Serializable
data class AdminContributor(
    val user: AdminUser,
    @SerialName("resolves_today") val resolvesToday: Int = 0,
    @SerialName("limit_today") val limitToday: Int = 0,
    @SerialName("videos_today") val videosToday: Int = 0,
    @SerialName("videos_total") val videosTotal: Int = 0,
    @SerialName("flagged_at") val flaggedAt: String? = null,
    @SerialName("review_decision") val reviewDecision: String? = null,
    @SerialName("trusted_at") val trustedAt: String? = null,
    @SerialName("trusted_by_username") val trustedByUsername: String? = null,
)

@Serializable
data class AdminContributorPage(
    val items: List<AdminContributor> = emptyList(),
    val total: Int = 0,
    val limit: Int = 25,
    val offset: Int = 0,
)

/** A music video or performance a contributor added. */
@Serializable
data class AdminContributedVideo(
    @SerialName("content_type") val contentType: String,
    val id: Long,
    val title: String,
    @SerialName("youtube_id") val youtubeId: String? = null,
    val thumbnail: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class AdminContributedVideoPage(
    val items: List<AdminContributedVideo> = emptyList(),
    val total: Int = 0,
    val limit: Int = 25,
    val offset: Int = 0,
)
