package app.musicrant.data.config

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Server-tunable client settings (`GET /app-config`, public + CDN-cached). */
@Serializable
data class AppConfigResponse(
    @SerialName("ads_enabled") val adsEnabled: Boolean = false,
    @SerialName("ad_interval") val adInterval: Int = 10,
    /** hCaptcha site key for the signup challenge; blank = don't challenge. */
    @SerialName("captcha_site_key") val captchaSiteKey: String = "",
)

class AppConfigApi(private val client: HttpClient) {
    suspend fun fetch(): AppConfigResponse = client.get("/app-config").body()
}

/**
 * Caches the config for the process. It changes rarely and is served from the CDN, so one
 * fetch is plenty; a failure falls back to defaults rather than blocking signup, matching
 * the server, which fails open when hCaptcha is unreachable. A failure isn't cached, so the
 * next call asks again instead of running without ads or the captcha until a restart.
 */
class AppConfigRepository(private val api: AppConfigApi) {
    private var cached: AppConfigResponse? = null

    suspend fun get(): AppConfigResponse =
        cached ?: runCatching { api.fetch().also { cached = it } }.getOrElse { AppConfigResponse() }
}
