package app.musicrant.data.media

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Serializable
data class MediaAccessResponse(
    val cookies: Map<String, String> = emptyMap(),
    @SerialName("expires_in") val expiresIn: Int = 0,
    val domain: String = "",
)

/**
 * Holds the CloudFront cookies that let this client read DM media.
 *
 * Cookies rather than signed URLs so the URLs stay stable and the image disk cache keeps
 * working. Refreshed on demand and re-fetched when the CDN rejects a request, which is the
 * only way we learn they expired.
 */
@OptIn(ExperimentalTime::class)
class MediaAccess(private val client: HttpClient) {

    private val mutex = Mutex()
    private var header: String = ""
    private var domain: String = ""
    private var expiresAtEpochSeconds: Long = 0

    /** `Cookie:` header value for [host], or empty if we hold nothing for it. */
    fun cookieHeaderFor(host: String): String =
        if (domain.isNotEmpty() && host.equals(domain, ignoreCase = true)) header else ""

    suspend fun refresh(force: Boolean = false) {
        mutex.withLock {
            val now = Clock.System.now().epochSeconds
            // Re-mint a minute early rather than racing the expiry.
            if (!force && header.isNotEmpty() && now < expiresAtEpochSeconds - 60) return
            val response = runCatching { client.get("/messaging/media-access").body<MediaAccessResponse>() }
                .getOrNull() ?: return
            if (response.cookies.isEmpty()) return
            header = response.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            domain = response.domain
            expiresAtEpochSeconds = now + response.expiresIn
        }
    }

    fun clear() {
        header = ""
        domain = ""
        expiresAtEpochSeconds = 0
    }
}
