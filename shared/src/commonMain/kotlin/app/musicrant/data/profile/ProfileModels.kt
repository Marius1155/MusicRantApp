package app.musicrant.data.profile

import app.musicrant.data.catalog.Colors12
import app.musicrant.data.review.ReviewResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A user's profile as seen by anyone (mirrors PublicProfileResponse). */
@Serializable
data class PublicProfile(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    val bio: String = "",
    val pronouns: String = "",
    @SerialName("profile_picture") val profilePicture: String? = null,
    @SerialName("banner_picture") val bannerPicture: String? = null,
    @SerialName("subscription_tier") val subscriptionTier: String = "free",
    @SerialName("is_founder") val isFounder: Boolean = false,
    val colors: Colors12? = null,
    @SerialName("banner_colors") val bannerColors: Colors12? = null,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("posts_count") val postsCount: Int = 0,
    @SerialName("is_self") val isSelf: Boolean = false,
    @SerialName("is_following") val isFollowing: Boolean = false,
    @SerialName("follows_you") val followsYou: Boolean = false,
    @SerialName("is_muted") val isMuted: Boolean = false,
    val pinned: List<ReviewResponse> = emptyList(),
    /** DEAFENING profile design; null = the standard profile. */
    val design: ProfileDesign? = null,
    /** Their favourites, one entry per category they've filled in. */
    val favorites: List<FavoriteCategory> = emptyList(),
)

@Serializable
data class ProfilePostItem(
    val post: ReviewResponse,
    @SerialName("self_reply") val selfReply: ReviewResponse? = null,
)

@Serializable
data class ProfilePostsResponse(
    val items: List<ProfilePostItem> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

@Serializable
data class ProfileRepliesResponse(
    val items: List<ReviewResponse> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

/** One row in a followers/following list (mirrors ConnectionUser). */
@Serializable
data class ConnectionUser(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_picture") val profilePicture: String? = null,
    @SerialName("is_following") val isFollowing: Boolean = false,
)

@Serializable
data class ConnectionsResponse(
    val items: List<ConnectionUser> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("display_name") val displayName: String? = null,
    val bio: String? = null,
    val pronouns: String? = null,
)

@Serializable
data class UpdateUsernameRequest(val username: String)

/**
 * The current user's own account (GET /users/me, mirrors ProfileResponse) — carries the raw
 * custom palette + the profile-picture palette the colors editor needs (the public profile only
 * exposes the resolved effective colors). Unknown fields are ignored by the JSON config.
 */
@Serializable
data class MyAccount(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    val bio: String = "",
    val pronouns: String = "",
    @SerialName("profile_picture") val profilePicture: String? = null,
    @SerialName("banner_picture") val bannerPicture: String? = null,
    /** False for Google/Apple-only accounts: they set a password rather than change one. */
    @SerialName("has_password") val hasPassword: Boolean = true,
    // custom palette (DEAFENING): 4 backgrounds + their text/star companions
    @SerialName("custom_primary_color_light") val customPrimaryLight: String = "",
    @SerialName("custom_primary_color_light_text") val customPrimaryLightText: String = "",
    @SerialName("custom_primary_color_light_star") val customPrimaryLightStar: String = "",
    @SerialName("custom_primary_color_dark") val customPrimaryDark: String = "",
    @SerialName("custom_primary_color_dark_text") val customPrimaryDarkText: String = "",
    @SerialName("custom_primary_color_dark_star") val customPrimaryDarkStar: String = "",
    @SerialName("custom_secondary_color_light") val customSecondaryLight: String = "",
    @SerialName("custom_secondary_color_light_text") val customSecondaryLightText: String = "",
    @SerialName("custom_secondary_color_light_star") val customSecondaryLightStar: String = "",
    @SerialName("custom_secondary_color_dark") val customSecondaryDark: String = "",
    @SerialName("custom_secondary_color_dark_text") val customSecondaryDarkText: String = "",
    @SerialName("custom_secondary_color_dark_star") val customSecondaryDarkStar: String = "",
    // profile-picture palette backgrounds (the "reset to picture colors" target)
    @SerialName("profile_picture_primary_color_light") val picPrimaryLight: String = "",
    @SerialName("profile_picture_primary_color_dark") val picPrimaryDark: String = "",
    @SerialName("profile_picture_secondary_color_light") val picSecondaryLight: String = "",
    @SerialName("profile_picture_secondary_color_dark") val picSecondaryDark: String = "",
) {
    /** True once the user has saved a custom palette (the background column is non-empty). */
    val hasCustomPalette: Boolean get() = customPrimaryLight.isNotBlank()
}

/**
 * The 4 chosen backgrounds plus optional text/star overrides for the DEAFENING custom palette
 * (PUT /users/me/colors). Null overrides are dropped on the wire, so the server falls back to
 * its auto-derived companion for that slot.
 */
@Serializable
data class CustomColorsRequest(
    @SerialName("primary_color_light") val primaryLight: String,
    @SerialName("primary_color_dark") val primaryDark: String,
    @SerialName("secondary_color_light") val secondaryLight: String,
    @SerialName("secondary_color_dark") val secondaryDark: String,
    @SerialName("primary_color_light_text") val primaryLightText: String? = null,
    @SerialName("primary_color_light_star") val primaryLightStar: String? = null,
    @SerialName("primary_color_dark_text") val primaryDarkText: String? = null,
    @SerialName("primary_color_dark_star") val primaryDarkStar: String? = null,
    @SerialName("secondary_color_light_text") val secondaryLightText: String? = null,
    @SerialName("secondary_color_light_star") val secondaryLightStar: String? = null,
    @SerialName("secondary_color_dark_text") val secondaryDarkText: String? = null,
    @SerialName("secondary_color_dark_star") val secondaryDarkStar: String? = null,
)

/** Testing-only: switch the current user's tier ("free" | "basic" | "pro"). */
@Serializable
data class DevTierRequest(val tier: String)

@Serializable
data class BookmarkCategory(
    val id: Long,
    val name: String,
    @SerialName("item_count") val itemCount: Int = 0,
)

@Serializable
data class CategoryListResponse(
    val items: List<BookmarkCategory> = emptyList(),
)

@Serializable
data class BookmarkFeedResponse(
    val items: List<ReviewResponse> = emptyList(),
    val total: Int = 0,
    val limit: Int = 20,
    val offset: Int = 0,
)


// Settings

/** Everything under /users/me/settings: push + per-type notification switches and who may @ you. */
@Serializable
data class UserSettings(
    @SerialName("push_enabled") val pushEnabled: Boolean = true,
    @SerialName("notif_likes") val notifLikes: Boolean = true,
    @SerialName("notif_replies") val notifReplies: Boolean = true,
    @SerialName("notif_reposts") val notifReposts: Boolean = true,
    @SerialName("notif_follows") val notifFollows: Boolean = true,
    @SerialName("notif_mentions") val notifMentions: Boolean = true,
    @SerialName("notif_messages") val notifMessages: Boolean = true,
    @SerialName("email_marketing") val emailMarketing: Boolean = false,
    @SerialName("mention_policy") val mentionPolicy: String = "EVERYONE",
    @SerialName("quick_reactions") val quickReactions: List<String> = emptyList(),
)

/** PATCH body: only the fields you set are changed. */
@Serializable
data class UpdateSettingsRequest(
    @SerialName("push_enabled") val pushEnabled: Boolean? = null,
    @SerialName("notif_likes") val notifLikes: Boolean? = null,
    @SerialName("notif_replies") val notifReplies: Boolean? = null,
    @SerialName("notif_reposts") val notifReposts: Boolean? = null,
    @SerialName("notif_follows") val notifFollows: Boolean? = null,
    @SerialName("notif_mentions") val notifMentions: Boolean? = null,
    @SerialName("notif_messages") val notifMessages: Boolean? = null,
    @SerialName("email_marketing") val emailMarketing: Boolean? = null,
    @SerialName("mention_policy") val mentionPolicy: String? = null,
    @SerialName("quick_reactions") val quickReactions: List<String>? = null,
)

@Serializable
data class RelationshipUser(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
data class RelationshipListResponse(val items: List<RelationshipUser> = emptyList())

/** A signed-in device/session. */
@Serializable
data class DeviceResponse(
    val id: Long,
    @SerialName("device_id") val deviceId: String,
    val platform: String,
    @SerialName("device_name") val deviceName: String? = null,
    @SerialName("has_push") val hasPush: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    val password: String,
    @SerialName("password_confirm") val passwordConfirm: String,
    val device: app.musicrant.data.auth.DeviceInfo? = null,
)

@Serializable
data class DeleteAccountRequest(
    @SerialName("current_password") val currentPassword: String? = null,
    @SerialName("confirm_username") val confirmUsername: String? = null,
)

@Serializable
data class SetPasswordRequest(
    val password: String,
    @SerialName("password_confirm") val passwordConfirm: String,
)

@Serializable
data class ChangeEmailRequest(
    @SerialName("new_email") val newEmail: String,
    @SerialName("current_password") val currentPassword: String? = null,
)

@Serializable
data class VerifyEmailChangeRequest(val code: String)
