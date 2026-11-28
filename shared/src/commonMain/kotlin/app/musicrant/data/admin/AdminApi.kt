package app.musicrant.data.admin

import app.musicrant.data.cover.CoverApi
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.sniffContentType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody

/** Every staff-only endpoint. All of these 403 for a non-admin, so the UI never shows them. */
class AdminApi(private val client: HttpClient) {

    suspend fun overview(): AdminOverview = client.get("/admin/overview").body()

    // Users

    suspend fun users(
        q: String? = null,
        suspended: Boolean? = null,
        comped: Boolean? = null,
        limit: Int = 25,
        offset: Int = 0,
    ): AdminUserPage = client.get("/admin/users") {
        q?.takeIf { it.isNotBlank() }?.let { parameter("q", it) }
        suspended?.let { parameter("suspended", it) }
        comped?.let { parameter("comped", it) }
        parameter("limit", limit)
        parameter("offset", offset)
    }.body()

    suspend fun user(userId: Long): AdminUser = client.get("/admin/users/$userId").body()

    suspend fun suspend(userId: Long, duration: String, reason: String?): AdminUser =
        client.post("/admin/users/$userId/suspend") {
            setBody(SuspendRequest(duration, reason?.takeIf { it.isNotBlank() }))
        }.body()

    suspend fun unsuspend(userId: Long): AdminUser =
        client.post("/admin/users/$userId/unsuspend").body()

    suspend fun close(userId: Long, reason: String?): AdminUser =
        client.post("/admin/users/$userId/close") {
            setBody(CloseAccountRequest(reason?.takeIf { it.isNotBlank() }))
        }.body()

    suspend fun reopen(userId: Long): AdminUser =
        client.post("/admin/users/$userId/reopen").body()

    suspend fun setRole(userId: Long, role: String): AdminUser =
        client.put("/admin/users/$userId/role") { setBody(RoleChangeRequest(role)) }.body()

    // Free premium

    suspend fun grantComp(userId: Long, req: CompGrantRequest) {
        client.post("/admin/users/$userId/comp") { setBody(req) }
    }

    suspend fun revokeComp(userId: Long) {
        client.delete("/admin/users/$userId/comp")
    }

    // Reports

    suspend fun reports(
        category: String? = null,
        status: String = "PENDING",
        limit: Int = 50,
        offset: Int = 0,
    ): AdminReportPage = client.get("/admin/reports") {
        category?.let { parameter("category", it) }
        parameter("status", status)
        parameter("limit", limit)
        parameter("offset", offset)
    }.body()

    suspend fun resolveReport(reportId: Long) {
        client.post("/admin/reports/$reportId/resolve")
    }

    suspend fun dismissReport(reportId: Long) {
        client.post("/admin/reports/$reportId/dismiss")
    }

    // Covers

    suspend fun pendingCovers(limit: Int = 50, offset: Int = 0): AdminCoverPage =
        client.get("/admin/covers/pending") {
            parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun approveCover(coverId: Long) {
        client.post("/admin/covers/$coverId/approve")
    }

    suspend fun disapproveCover(coverId: Long) {
        client.post("/admin/covers/$coverId/disapprove")
    }

    suspend fun replaceCover(coverId: Long, token: String) {
        client.post("/admin/covers/$coverId/replace") { setBody(ReplaceCoverRequest(token)) }
    }

    // Contributors (D9)

    suspend fun contributors(which: String, q: String?, limit: Int = 25, offset: Int = 0): AdminContributorPage =
        client.get("/admin/contributors/$which") {
            q?.takeIf { it.isNotBlank() }?.let { parameter("q", it) }
            parameter("limit", limit)
            parameter("offset", offset)
        }.body()

    suspend fun approveContributor(userId: Long): AdminContributor =
        client.post("/admin/contributors/$userId/approve").body()

    suspend fun dismissContributor(userId: Long): AdminContributor =
        client.post("/admin/contributors/$userId/dismiss").body()

    suspend fun revokeContributor(userId: Long): AdminContributor =
        client.delete("/admin/contributors/$userId/trusted").body()

    suspend fun contributedVideos(userId: Long, limit: Int = 25, offset: Int = 0): AdminContributedVideoPage =
        client.get("/admin/contributors/$userId/videos") {
            parameter("limit", limit)
            parameter("offset", offset)
        }.body()

    // Audit

    suspend fun audit(
        targetType: String? = null,
        targetId: Long? = null,
        limit: Int = 50,
        offset: Int = 0,
    ): AdminActionPage = client.get("/admin/audit") {
        targetType?.let { parameter("target_type", it) }
        targetId?.let { parameter("target_id", it) }
        parameter("limit", limit)
        parameter("offset", offset)
    }.body()
}

class AdminRepository(
    private val api: AdminApi,
    private val coverApi: CoverApi,
    private val uploader: S3Uploader,
) {
    suspend fun overview() = api.overview()

    suspend fun users(q: String?, suspended: Boolean?, comped: Boolean?, offset: Int = 0) =
        api.users(q, suspended, comped, offset = offset)

    suspend fun user(userId: Long) = api.user(userId)

    suspend fun suspend(userId: Long, duration: String, reason: String?) =
        api.suspend(userId, duration, reason)

    suspend fun unsuspend(userId: Long) = api.unsuspend(userId)

    suspend fun close(userId: Long, reason: String?) = api.close(userId, reason)

    suspend fun reopen(userId: Long) = api.reopen(userId)

    suspend fun setRole(userId: Long, role: String) = api.setRole(userId, role)

    /** Give a user premium for nothing. [lifetime] leaves it in place until an admin removes it. */
    suspend fun grantComp(
        userId: Long, tier: String, lifetime: Boolean, expiresAt: String?, reason: String?,
    ): AdminUser {
        api.grantComp(userId, CompGrantRequest(
            tier = tier,
            lifetime = lifetime,
            expiresAt = if (lifetime) null else expiresAt,
            reason = reason?.takeIf { it.isNotBlank() },
        ))
        return api.user(userId)  // re-read so the row shows the new provenance
    }

    suspend fun revokeComp(userId: Long): AdminUser {
        api.revokeComp(userId)
        return api.user(userId)
    }

    suspend fun reports(category: String?, status: String, offset: Int = 0) =
        api.reports(category, status, offset = offset)

    suspend fun resolveReport(reportId: Long) = api.resolveReport(reportId)

    suspend fun dismissReport(reportId: Long) = api.dismissReport(reportId)

    suspend fun pendingCovers(offset: Int = 0) = api.pendingCovers(offset = offset)

    suspend fun approveCover(coverId: Long) = api.approveCover(coverId)

    suspend fun disapproveCover(coverId: Long) = api.disapproveCover(coverId)

    /**
     * Turn down a submission and put the admin's own artwork up instead: upload through the
     * ordinary signed-upload route, then hand the server that token so it swaps the two in one
     * step (the album is never left without a cover in between).
     */
    suspend fun replaceCover(coverId: Long, projectId: Long, bytes: ByteArray) {
        val ticket = coverApi.uploadUrl(projectId, UploadRequest(sniffContentType(bytes), bytes.size))
        uploader.upload(ticket.uploadUrl, ticket.headers, ticket.contentType(), bytes)
        api.replaceCover(coverId, ticket.token)
    }

    suspend fun audit(targetType: String? = null, targetId: Long? = null, offset: Int = 0) =
        api.audit(targetType, targetId, offset = offset)

    /** [which] = "pending" (passed today's limit, waiting) or "trusted" (approved past it). */
    suspend fun contributors(which: String, q: String?, offset: Int = 0) = api.contributors(which, q, offset = offset)

    suspend fun approveContributor(userId: Long) = api.approveContributor(userId)

    suspend fun dismissContributor(userId: Long) = api.dismissContributor(userId)

    suspend fun revokeContributor(userId: Long) = api.revokeContributor(userId)

    suspend fun contributedVideos(userId: Long, offset: Int = 0) = api.contributedVideos(userId, offset = offset)
}
