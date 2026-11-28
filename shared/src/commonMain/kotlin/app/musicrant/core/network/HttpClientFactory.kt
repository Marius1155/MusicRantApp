package app.musicrant.core.network

import app.musicrant.core.offline.Connectivity
import app.musicrant.core.AppConfig
import app.musicrant.core.platform.platformInfo
import app.musicrant.core.storage.TokenStore
import app.musicrant.data.auth.DeviceInfo
import app.musicrant.data.auth.RefreshRequest
import app.musicrant.data.auth.TokenResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.authProviders
import io.ktor.client.plugins.auth.providers.BearerAuthProvider
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

val appJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    explicitNulls = false
    coerceInputValues = true // null for a non-null field with a default -> use the default
}

/** Builds the shared Ktor client: JSON, base URL, bearer auth with 401 auto-refresh. */
fun createHttpClient(engine: HttpClientEngine, tokenStore: TokenStore, logRequests: Boolean = false): HttpClient =
    HttpClient(engine) {
        expectSuccess = false

        install(ContentNegotiation) {
            json(appJson)
        }

        // Catalog (music) search on Postgres FTS is currently very slow at full catalog size
        // (broad queries measured >30s) until the Meilisearch migration lands; allow slow-but-
        // accurate responses through instead of failing. Revisit (lower) once search is fast.
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            socketTimeoutMillis = 60_000
        }

        // Debug builds only: the device log is readable by anyone with the phone on a cable,
        // and URLs carry search text and email addresses.
        if (logRequests) install(Logging) {
            level = LogLevel.INFO
            // INFO prints only the URL; kept off the socket anyway (older builds put the token in it).
            filter { request -> request.url.pathSegments.lastOrNull() != "ws" }
        }

        install(WebSockets)

        defaultRequest {
            url(AppConfig.BASE_URL)
            contentType(ContentType.Application.Json)
        }

        install(Auth) {
            bearer {
                loadTokens {
                    val access = tokenStore.accessToken
                    val refresh = tokenStore.refreshToken
                    if (access != null && refresh != null) BearerTokens(access, refresh) else null
                }
                refreshTokens {
                    val refresh = tokenStore.refreshToken ?: return@refreshTokens null
                    val info = platformInfo()
                    try {
                        val resp: TokenResponse = client.post("${AppConfig.BASE_URL}/auth/refresh") {
                            markAsRefreshTokenRequest()
                            contentType(ContentType.Application.Json)
                            setBody(
                                RefreshRequest(
                                    refreshToken = refresh,
                                    device = DeviceInfo(
                                        deviceId = tokenStore.deviceId(),
                                        platform = info.os,
                                        deviceName = info.deviceName,
                                    ),
                                )
                            )
                        }.body()
                        tokenStore.saveTokens(resp.accessToken, resp.refreshToken)
                        BearerTokens(resp.accessToken, resp.refreshToken)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        // Only the server saying the refresh token is dead (reset, logout-all,
                        // expired) ends the session. A 429 or 5xx is its problem, not ours.
                        if (e.status == 401 || e.status == 403) tokenStore.clear()
                        null
                    } catch (e: Throwable) {
                        // No connection / timeout: keep the tokens, or a tunnel logs people out.
                        null
                    }
                }
                // Public, viewer-independent catalog GETs are sent anonymously so Cloudflare
                // can cache them at the edge (it bypasses cache for requests with an
                // Authorization header). Everything else carries the bearer token.
                sendWithoutRequest { request ->
                    val path = "/" + request.url.pathSegments.filter { it.isNotEmpty() }.joinToString("/")
                    // The socket sets its own header from the TokenStore (fresher than this
                    // plugin's cached token, which would otherwise replace it).
                    if (path == "/ws") return@sendWithoutRequest false
                    !(request.method == HttpMethod.Get && isCacheablePublicGet(path))
                }
            }
        }

        HttpResponseValidator {
            // Feeds the offline banner (D18): any answer from the server means it's reachable,
            // a failure below HTTP (no route, timeout, TLS, DNS) means it isn't.
            handleResponseExceptionWithRequest { cause, _ ->
                if (Connectivity.isNetworkFailure(cause)) Connectivity.markUnreachable()
            }
            validateResponse { response ->
                Connectivity.markReachable()
                // Only 4xx/5xx are errors. In particular 101 (Switching Protocols) is the
                // successful WebSocket upgrade — treating it as a failure kills every socket.
                if (response.status.value < 400) return@validateResponse
                val raw = runCatching { response.bodyAsText() }.getOrDefault("")
                val message = parseDetail(raw) ?: "Something went wrong (${response.status.value})."
                val retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
                throw ApiException(response.status.value, message, retryAfter)
            }
        }
    }

/**
 * Drops the Ktor Auth plugin's in-memory token cache so the next request re-runs `loadTokens`
 * and reads whatever is now in the TokenStore. Ktor caches the loaded BearerTokens and only
 * refreshes on a 401, so after a logout+login the still-valid old access token would otherwise
 * keep being sent (the app would show the previous account until it's restarted).
 */
fun HttpClient.clearBearerCache() {
    runCatching { authProviders.filterIsInstance<BearerAuthProvider>().forEach { it.clearToken() } }
}

/**
 * A plain client for third-party hosts (S3 uploads, Giphy) — no bearer auth, so our
 * access token never leaks to external services. JSON only; multipart is added per-request.
 */
fun createPlainClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) {
        expectSuccess = false
        install(ContentNegotiation) { json(appJson) }
        // Uploads to S3 go through this client. Without these, OkHttp's 10s read/write
        // defaults applied, so a photo on a slow connection failed with a socket timeout.
        install(HttpTimeout) {
            connectTimeoutMillis = 20_000
            socketTimeoutMillis = 60_000
            requestTimeoutMillis = 180_000
        }
    }

/** Wrapper so Koin can distinguish the external client from the authed app client. */
class ExternalHttpClient(val client: HttpClient)

/**
 * Whether a GET path is a public, viewer-independent catalog endpoint (marked `cache_public`
 * on the API). These must be requested without the Authorization header so Cloudflare caches
 * them. Viewer-dependent reads (feed, profiles, object reviews, bookmarks) are excluded.
 */
private fun isCacheablePublicGet(path: String): Boolean {
    if (path.startsWith("/admin/") || path.endsWith("/song-ranking")) return false
    // People and post search depend on the viewer (blocked/muted accounts are left out, posts
    // carry your like/bookmark state), so they must go out signed in.
    if (path == "/search/users" || path == "/search/reviews") return false
    return path == "/browse" ||
        path == "/app-config" ||
        path.startsWith("/search/") ||
        path.startsWith("/projects/") ||
        path.startsWith("/songs/") ||
        path.startsWith("/genres/") ||
        path.startsWith("/artists/") ||
        path == "/events" || path.startsWith("/events/") ||
        path == "/event-series" || path.startsWith("/event-series/") ||
        path.startsWith("/music-videos/") ||
        path.startsWith("/performances/") ||
        path.startsWith("/covers/")
}

/** Pulls a readable message out of FastAPI's `{"detail": ...}` (string or validation list). */
private fun parseDetail(raw: String): String? {
    if (raw.isBlank()) return null
    val detail = runCatching { appJson.parseToJsonElement(raw).jsonObject["detail"] }.getOrNull()
        ?: return null
    return when (detail) {
        is JsonPrimitive -> detail.content
        is JsonArray -> detail.firstOrNull()
            ?.let { (it as? JsonObject)?.get("msg")?.jsonPrimitive?.content }
            ?.removePrefix("Value error, ")
        else -> null
    }
}
