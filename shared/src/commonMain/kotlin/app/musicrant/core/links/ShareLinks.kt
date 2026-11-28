package app.musicrant.core.links

import app.musicrant.data.catalog.ContentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Something a link points at: a post ("reviews") or a catalog object, by its content type. */
data class LinkTarget(val contentType: String, val id: Long)

/**
 * Public links: `https://musicrant.app/{path}/{id}`, one path per shareable type. The same
 * table builds links for the share sheet and reads them back when one opens the app, so the
 * two can't drift. Also accepts `musicrant://{path}/{id}`, the scheme the website's
 * "Open in app" button uses where universal/app links don't fire (in-app browsers, typed URLs).
 */
object ShareLinks {
    const val HOST = "musicrant.app"
    const val SCHEME = "musicrant"

    private val PATHS = mapOf(
        "reviews" to "posts",
        ContentType.PROJECTS to "projects",
        ContentType.SONGS to "songs",
        ContentType.MUSIC_VIDEOS to "music-videos",
        ContentType.PERFORMANCE_VIDEOS to "performances",
        ContentType.COVERS to "covers",
        ContentType.EVENTS to "events",
        ContentType.EVENT_SERIES to "event-series",
        ContentType.ARTISTS to "artists",
    )
    private val TYPES = PATHS.entries.associate { (type, path) -> path to type }

    /** Every path segment a link can start with (the app-link filters list the same set). */
    val paths: Collection<String> get() = PATHS.values

    fun urlFor(contentType: String, id: Long): String? = PATHS[contentType]?.let { "https://$HOST/$it/$id" }

    fun parse(url: String): LinkTarget? {
        val rest = when {
            url.startsWith("$SCHEME://") -> url.removePrefix("$SCHEME://")
            else -> {
                val noScheme = url.substringAfter("://", missingDelimiterValue = "")
                val host = noScheme.substringBefore('/')
                if (host != HOST && host != "www.$HOST") return null
                noScheme.substringAfter('/', missingDelimiterValue = "")
            }
        }
        val parts = rest.substringBefore('?').substringBefore('#').trim('/').split('/')
        if (parts.size != 2) return null
        val type = TYPES[parts[0]] ?: return null
        val id = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        return LinkTarget(type, id)
    }
}

/**
 * A link that opened the app, waiting for the signed-in shell to route it. Platform code calls
 * [handle]; MainScreen observes [pending]. It stays pending through login, so a link tapped
 * while signed out still lands once the user is in.
 */
object DeepLinks {
    private val _pending = MutableStateFlow<LinkTarget?>(null)
    val pending: StateFlow<LinkTarget?> = _pending.asStateFlow()

    /** Returns true when [url] was one of ours (so the caller can stop offering it elsewhere). */
    fun handle(url: String): Boolean {
        val target = ShareLinks.parse(url) ?: return false
        _pending.value = target
        return true
    }

    fun consume() { _pending.value = null }
}
