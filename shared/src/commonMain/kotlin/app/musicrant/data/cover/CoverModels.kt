package app.musicrant.data.cover

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Presigned upload plus the token to echo back when confirming an alternative cover. */
@Serializable
data class CoverUploadUrlResponse(
    @SerialName("upload_url") val uploadUrl: String,
    val headers: Map<String, String> = emptyMap(),
    @SerialName("media_token") val mediaToken: String = "",
    @SerialName("expires_in") val expiresIn: Int = 0,
    val token: String,
) {
    fun contentType(): String =
        headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: "application/octet-stream"
}

@Serializable
data class ConfirmCoverRequest(val token: String)

@Serializable
data class CoverResponse(
    val id: Long,
    @SerialName("object_id") val objectId: Long,
    val image: String,
    val status: String = "pending",
    val position: Int = 0,
)
