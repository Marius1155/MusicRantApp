package app.musicrant.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** FastAPI returns `{"detail": "..."}` for HTTPException and a list for validation errors. */
@Serializable
data class ApiErrorBody(
    @SerialName("detail") val detail: JsonElement? = null,
)

/** Thrown for any non-2xx response, carrying a human-readable message and status. */
class ApiException(
    val status: Int,
    override val message: String,
    /** Seconds to wait, parsed from a 429 Retry-After header when present. */
    val retryAfterSeconds: Long? = null,
) : Exception(message)
