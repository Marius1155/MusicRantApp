package app.musicrant.data.cover

import app.musicrant.data.media.S3Uploader
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.sniffContentType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody

/** Alternative album covers: signed upload, confirm (creates a PENDING cover), and the admin
 * approve used to auto-confirm a staff member's own upload. */
class CoverApi(private val client: HttpClient) {

    suspend fun uploadUrl(projectId: Long, req: UploadRequest): CoverUploadUrlResponse =
        client.post("/projects/$projectId/covers/upload-url") { setBody(req) }.body()

    suspend fun confirm(projectId: Long, token: String): CoverResponse =
        client.post("/projects/$projectId/covers") { setBody(ConfirmCoverRequest(token)) }.body()

    suspend fun approve(coverId: Long): CoverResponse =
        client.post("/admin/covers/$coverId/approve").body()
}

class CoverRepository(
    private val api: CoverApi,
    private val uploader: S3Uploader,
) {
    /** Upload a square cover image for a project. When [autoApprove] (uploader is staff) the
     * cover is approved immediately; otherwise it stays pending for moderation. */
    suspend fun addCover(projectId: Long, bytes: ByteArray, autoApprove: Boolean): CoverResponse {
        val ticket = api.uploadUrl(projectId, UploadRequest(sniffContentType(bytes), bytes.size))
        uploader.upload(ticket.uploadUrl, ticket.headers, ticket.contentType(), bytes)
        val cover = api.confirm(projectId, ticket.token)
        return if (autoApprove) runCatching { api.approve(cover.id) }.getOrDefault(cover) else cover
    }
}
