package app.musicrant.core.media

import app.musicrant.core.platform.saveToGallery
import app.musicrant.data.media.MediaAccess
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess

/**
 * Saves a photo, video or GIF from the app to the device's photo library. Downloads through the
 * same cookie-carrying client images use, so private DM media works as well as public posts.
 */
class MediaSaver(access: MediaAccess, engine: HttpClientEngine) {
    private val client: HttpClient by lazy { mediaHttpClient(access, engine) }

    /** Null on success, else a short reason to show. */
    suspend fun save(url: String, isVideo: Boolean): String? = runCatching {
        val response = client.get(url)
        if (!response.status.isSuccess()) return "Couldn't download it (${response.status.value})."
        val bytes = response.readRawBytes()
        val isGif = url.substringBefore('?').endsWith(".gif", ignoreCase = true) || url.contains("giphy", ignoreCase = true)
        if (saveToGallery(bytes, isVideo = isVideo, isGif = isGif)) null
        else "Couldn't save it. Check the app's photo access in Settings."
    }.getOrElse { "Couldn't save it." }
}
