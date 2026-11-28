package app.musicrant.data.profile

import app.musicrant.core.offline.OfflineCache
import app.musicrant.data.media.ConfirmUploadRequest
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.UploadTicket
import app.musicrant.core.network.clearBearerCache
import app.musicrant.core.platform.platformInfo
import app.musicrant.core.push.PushController
import app.musicrant.core.storage.TokenStore
import app.musicrant.data.auth.DeviceInfo
import app.musicrant.data.auth.TokenResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody

/** Profiles, follow graph, profile editing, pins, and bookmark listing. */
class ProfileApi(private val client: HttpClient) {

    suspend fun me(): MyAccount = client.get("/users/me").body()

    suspend fun profile(userId: Long): PublicProfile = client.get("/users/$userId").body()

    // Profile picture (any user) + banner (DEAFENING). Two-step: get signed params, the client
    // uploads straight to S3, then confirm so the server reads the asset back + colors.
    suspend fun profilePictureUploadUrl(req: UploadRequest): UploadTicket =
        client.post("/users/me/profile-picture/upload-url") { setBody(req) }.body()

    suspend fun confirmProfilePicture(req: ConfirmUploadRequest): MyAccount =
        client.put("/users/me/profile-picture") { setBody(req) }.body()

    suspend fun deleteProfilePicture() {
        client.delete("/users/me/profile-picture")
    }

    suspend fun bannerUploadUrl(req: UploadRequest): UploadTicket =
        client.post("/users/me/banner/upload-url") { setBody(req) }.body()

    // DEAFENING profile design (Profile Studio)
    suspend fun saveDesign(design: ProfileDesign): ProfileDesign? =
        client.put("/users/me/profile-design") { setBody(DesignBody(design)) }.body<DesignBody>().design

    suspend fun resetDesign() { client.delete("/users/me/profile-design") }

    suspend fun designImageUploadUrl(req: UploadRequest): UploadTicket =
        client.post("/users/me/design-images/upload-url") { setBody(req) }.body()

    suspend fun confirmDesignImage(req: ConfirmUploadRequest): String =
        client.put("/users/me/design-images") { setBody(req) }.body<DesignImage>().url

    suspend fun confirmBanner(req: ConfirmUploadRequest): MyAccount =
        client.put("/users/me/banner") { setBody(req) }.body()

    suspend fun deleteBanner() {
        client.delete("/users/me/banner")
    }

    suspend fun setColors(req: CustomColorsRequest): MyAccount =
        client.put("/users/me/colors") { setBody(req) }.body()

    suspend fun clearColors(): MyAccount = client.delete("/users/me/colors").body()

    suspend fun posts(userId: Long, cursor: Long? = null, limit: Int = 20): ProfilePostsResponse =
        client.get("/users/$userId/posts") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()

    suspend fun replies(userId: Long, cursor: Long? = null, limit: Int = 20): ProfileRepliesResponse =
        client.get("/users/$userId/replies") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()

    // followers/following paginate by offset; next_cursor is the next offset.
    suspend fun followers(userId: Long, offset: Long? = null, limit: Int = 30): ConnectionsResponse =
        client.get("/users/$userId/followers") {
            offset?.let { parameter("offset", it) }; parameter("limit", limit)
        }.body()

    suspend fun following(userId: Long, offset: Long? = null, limit: Int = 30): ConnectionsResponse =
        client.get("/users/$userId/following") {
            offset?.let { parameter("offset", it) }; parameter("limit", limit)
        }.body()

    suspend fun follow(userId: Long) {
        client.post("/users/$userId/follow")
    }

    suspend fun unfollow(userId: Long) {
        client.delete("/users/$userId/follow")
    }

    suspend fun updateProfile(req: UpdateProfileRequest): PublicProfile =
        client.patch("/users/me") { setBody(req) }.body()

    suspend fun changeUsername(username: String) {
        client.patch("/users/me/username") { setBody(UpdateUsernameRequest(username)) }
    }

    /** Testing-only tier switch (guarded server-side; see /users/me/dev-tier). */
    suspend fun setTier(tier: String) {
        client.post("/users/me/dev-tier") { setBody(DevTierRequest(tier)) }
    }

    suspend fun pin(reviewId: Long) {
        client.put("/users/me/pinned/$reviewId")
    }

    suspend fun unpin(reviewId: Long) {
        client.delete("/users/me/pinned/$reviewId")
    }

    /** Replaces one favourites category with [ids], first = number one. Empty clears it. */
    suspend fun setFavorites(contentType: String, ids: List<Long>): FavoriteCategory =
        client.put("/users/me/favorites/$contentType") { setBody(SetFavoritesRequest(ids)) }.body()

    // Settings, safety and account management.

    suspend fun settings(): UserSettings = client.get("/users/me/settings").body()

    suspend fun updateSettings(req: UpdateSettingsRequest): UserSettings =
        client.patch("/users/me/settings") { setBody(req) }.body()

    suspend fun blocks(): RelationshipListResponse = client.get("/users/me/blocks").body()
    suspend fun mutes(): RelationshipListResponse = client.get("/users/me/mutes").body()

    suspend fun block(userId: Long) { client.post("/users/$userId/block") }
    suspend fun unblock(userId: Long) { client.delete("/users/$userId/block") }
    suspend fun mute(userId: Long) { client.post("/users/$userId/mute") }
    suspend fun unmute(userId: Long) { client.delete("/users/$userId/mute") }

    suspend fun devices(): List<DeviceResponse> = client.get("/users/me/devices").body()
    suspend fun revokeDevice(devicePk: Long) { client.delete("/users/me/devices/$devicePk") }

    suspend fun changePassword(req: ChangePasswordRequest): TokenResponse =
        client.post("/auth/change-password") { setBody(req) }.body()

    /** For accounts made with Google/Apple, which have no password to change. */
    suspend fun setPassword(req: SetPasswordRequest) {
        client.post("/auth/set-password") { setBody(req) }
    }

    /** Emails a code to [ChangeEmailRequest.newEmail]; confirmed with [verifyEmailChange]. */
    suspend fun requestEmailChange(req: ChangeEmailRequest) {
        client.post("/users/me/email") { setBody(req) }
    }

    suspend fun verifyEmailChange(code: String): MyAccount =
        client.post("/users/me/email/verify") { setBody(VerifyEmailChangeRequest(code)) }.body()

    /** Signs out every session, this one included. */
    suspend fun logoutAll() {
        client.post("/auth/logout-all")
    }

    suspend fun deleteAccount(req: DeleteAccountRequest) {
        client.delete("/users/me") { setBody(req) }
    }

    suspend fun bookmarkCategories(): CategoryListResponse =
        client.get("/bookmark-categories").body()

    suspend fun bookmarks(
        categoryId: Long? = null,
        uncategorized: Boolean = false,
        offset: Int = 0,
        limit: Int = 20,
    ): BookmarkFeedResponse =
        client.get("/bookmarks") {
            categoryId?.let { parameter("category_id", it) }
            if (uncategorized) parameter("uncategorized", true)
            parameter("offset", offset); parameter("limit", limit)
        }.body()
}

class ProfileRepository(
    private val api: ProfileApi,
    private val tokenStore: TokenStore,
    private val client: HttpClient,
    private val push: PushController,
    private val cache: OfflineCache,
) {
    suspend fun me() = api.me()
    suspend fun profile(userId: Long): PublicProfile =
        cache.load("profile-$userId", PublicProfile.serializer()) { api.profile(userId) }
    suspend fun profilePictureUploadUrl(req: UploadRequest) = api.profilePictureUploadUrl(req)
    suspend fun confirmProfilePicture(req: ConfirmUploadRequest) = api.confirmProfilePicture(req)
    suspend fun deleteProfilePicture() = api.deleteProfilePicture()
    suspend fun bannerUploadUrl(req: UploadRequest) = api.bannerUploadUrl(req)
    suspend fun confirmBanner(req: ConfirmUploadRequest) = api.confirmBanner(req)
    suspend fun saveDesign(design: ProfileDesign) = api.saveDesign(design)
    suspend fun resetDesign() = api.resetDesign()
    suspend fun designImageUploadUrl(req: UploadRequest) = api.designImageUploadUrl(req)
    suspend fun confirmDesignImage(req: ConfirmUploadRequest) = api.confirmDesignImage(req)
    suspend fun deleteBanner() = api.deleteBanner()
    suspend fun setColors(req: CustomColorsRequest) = api.setColors(req)
    suspend fun clearColors() = api.clearColors()
    suspend fun posts(userId: Long, cursor: Long? = null): ProfilePostsResponse =
        if (cursor == null) cache.load("profile-posts-$userId", ProfilePostsResponse.serializer()) { api.posts(userId, null) }
        else api.posts(userId, cursor)
    suspend fun replies(userId: Long, cursor: Long? = null) = api.replies(userId, cursor)
    suspend fun followers(userId: Long, offset: Long? = null) = api.followers(userId, offset)
    suspend fun following(userId: Long, offset: Long? = null) = api.following(userId, offset)
    suspend fun follow(userId: Long) = api.follow(userId)
    suspend fun unfollow(userId: Long) = api.unfollow(userId)
    suspend fun updateProfile(req: UpdateProfileRequest) = api.updateProfile(req)
    suspend fun changeUsername(username: String) = api.changeUsername(username)
    suspend fun setTier(tier: String) = api.setTier(tier)
    suspend fun pin(reviewId: Long) = api.pin(reviewId)
    suspend fun unpin(reviewId: Long) = api.unpin(reviewId)
    suspend fun setFavorites(contentType: String, ids: List<Long>) = api.setFavorites(contentType, ids)
    suspend fun settings() = api.settings()
    suspend fun updateSettings(req: UpdateSettingsRequest) = api.updateSettings(req)
    suspend fun blocks() = api.blocks().items
    suspend fun mutes() = api.mutes().items
    suspend fun block(userId: Long) = api.block(userId)
    suspend fun unblock(userId: Long) = api.unblock(userId)
    suspend fun mute(userId: Long) = api.mute(userId)
    suspend fun unmute(userId: Long) = api.unmute(userId)
    suspend fun devices() = api.devices()
    suspend fun revokeDevice(devicePk: Long) = api.revokeDevice(devicePk)
    /**
     * The server signs out every session, this one included, and answers with fresh tokens
     * for this device. They must replace the old ones at once: the old access token is
     * refused from the next request.
     */
    suspend fun changePassword(req: ChangePasswordRequest) {
        val info = platformInfo()
        val device = DeviceInfo(
            deviceId = tokenStore.deviceId(),
            platform = info.os,
            deviceName = info.deviceName,
            fcmToken = push.currentToken(),  // the device row is recreated; keep its pushes
        )
        val tokens = api.changePassword(req.copy(device = device))
        tokenStore.saveTokens(tokens.accessToken, tokens.refreshToken)
        client.clearBearerCache()
    }
    suspend fun setPassword(req: SetPasswordRequest) = api.setPassword(req)
    suspend fun requestEmailChange(req: ChangeEmailRequest) = api.requestEmailChange(req)
    suspend fun verifyEmailChange(code: String) = api.verifyEmailChange(code)
    suspend fun logoutAll() = api.logoutAll()
    suspend fun deleteAccount(password: String?, confirmUsername: String) =
        api.deleteAccount(DeleteAccountRequest(password, confirmUsername))

    suspend fun bookmarkCategories() = api.bookmarkCategories()
    suspend fun bookmarks(categoryId: Long? = null, uncategorized: Boolean = false, offset: Int = 0) =
        api.bookmarks(categoryId, uncategorized, offset)
}

@kotlinx.serialization.Serializable
private data class DesignBody(val design: ProfileDesign? = null)

@kotlinx.serialization.Serializable
private data class DesignImage(val url: String)
