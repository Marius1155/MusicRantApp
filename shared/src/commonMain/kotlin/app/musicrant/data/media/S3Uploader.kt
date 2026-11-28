package app.musicrant.data.media

import app.musicrant.core.network.ExternalHttpClient
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Uploads bytes straight to S3 with a presigned PUT from our API.
 *
 * A plain PUT with the raw body, deliberately: presigned POST would mean multipart/form-data,
 * and the Darwin engine drops the text parts of a multipart request (the reason the old
 * Cloudinary uploader had to base64 everything into a urlencoded form). One body, no fields,
 * and no 33% base64 overhead.
 */
class S3Uploader(private val external: ExternalHttpClient) {

    suspend fun upload(ticket: UploadTicket, bytes: ByteArray) =
        put(ticket.uploadUrl, ticket.headers, ticket.contentType(), bytes)

    /** A video: streamed from its file, never loaded whole (D17). */
    suspend fun uploadFile(url: String, headers: Map<String, String>, contentType: String, path: String) =
        app.musicrant.core.platform.putFile(url, headers, contentType, path)

    /** Same PUT for a post/reply photo, whose ticket arrives inside the media response. */
    suspend fun upload(url: String, headers: Map<String, String>, contentType: String, bytes: ByteArray) =
        put(url, headers, contentType, bytes)

    private suspend fun put(
        url: String, headers: Map<String, String>, contentType: String, bytes: ByteArray,
    ) {
        val response: HttpResponse = external.client.put(url) {
            headers.forEach { (name, value) ->
                if (!name.equals("Content-Type", ignoreCase = true)) header(name, value)
            }
            contentType(ContentType.parse(contentType))
            setBody(bytes)
        }
        if (!response.status.isSuccess()) {
            val body = runCatching { response.bodyAsText() }.getOrDefault("")
            error("Upload failed (${response.status.value}): ${body.take(300)}")
        }
    }
}

/** What POST .../upload-url returns: where to PUT, and the token that identifies it at confirm. */
@Serializable
data class UploadTicket(
    @SerialName("upload_url") val uploadUrl: String,
    val headers: Map<String, String> = emptyMap(),
    @SerialName("media_token") val mediaToken: String,
    @SerialName("expires_in") val expiresIn: Int = 900,
) {
    /** S3 signs Content-Type, so it has to match what was signed exactly. */
    fun contentType(): String =
        headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: "application/octet-stream"
}

@Serializable
data class UploadRequest(
    @SerialName("content_type") val contentType: String,
    val size: Int,
)

@Serializable
data class ConfirmUploadRequest(
    @SerialName("media_token") val mediaToken: String,
)

/** Media type from the bytes themselves; the picker's file name lies on Android. */
fun sniffContentType(bytes: ByteArray): String = when {
    bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
    bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() -> "image/png"
    bytes.size >= 12 && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "image/webp"
    bytes.size >= 12 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
        bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte() -> "image/heic"
    else -> "image/jpeg"
}
