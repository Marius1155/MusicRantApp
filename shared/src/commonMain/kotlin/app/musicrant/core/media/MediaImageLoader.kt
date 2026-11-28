package app.musicrant.core.media

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import app.musicrant.data.media.MediaAccess
import coil3.map.Mapper
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.header
import coil3.memory.MemoryCache
import coil3.request.Options
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.pxOrElse
import okio.Path.Companion.toPath

/**
 * Rewrites every image URL to the rendition that fits the box it is being drawn into.
 *
 * Registered on the ImageLoader rather than at the ~50 AsyncImage call sites: Coil resolves
 * the target size before mapping, so this is the one place that knows both the URL and how
 * big it will be drawn. A null return leaves the request untouched.
 */
class RenditionMapper : Mapper<String, String> {
    override fun map(data: String, options: Options): String? {
        val target = options.size.longestSidePx() ?: return null
        val sized = sizedUrl(data, target)
        return if (sized == data) null else sized
    }
}

/** Null when either axis is unconstrained: no size to snap to, so leave the URL alone. */
private fun coil3.size.Size.longestSidePx(): Int? {
    val w = (width as? Dimension.Pixels)?.px ?: width.pxOrElse { 0 }
    val h = (height as? Dimension.Pixels)?.px ?: height.pxOrElse { 0 }
    val longest = maxOf(w, h)
    return if (longest > 0) longest else null
}

private const val DISK_CACHE_BYTES = 256L * 1024 * 1024

fun newImageLoader(context: PlatformContext, access: MediaAccess, engine: HttpClientEngine): ImageLoader =
    ImageLoader.Builder(context)
        .components {
            add(RenditionMapper())
            // DM media is behind CloudFront signed cookies, so image requests need their own
            // client: Coil's default one knows nothing about them.
            add(KtorNetworkFetcherFactory(httpClient = { mediaHttpClient(access, engine) }))
        }
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, 0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(imageCacheDir(context).toPath().resolve("musicrant_images"))
                .maxSizeBytes(DISK_CACHE_BYTES)
                .build()
        }
        .crossfade(true)
        .build()


/** Image client that attaches the DM media cookies, and nothing else. */
internal fun mediaHttpClient(access: MediaAccess, engine: HttpClientEngine): HttpClient =
    HttpClient(engine) {
        expectSuccess = false
        install(mediaCookies(access))
    }

/**
 * Attaches the DM cookies to requests for the media host.
 *
 * Not `defaultRequest`: that runs its block on a separate builder and merges the result into
 * the real request afterwards, so `url.host` inside it is the default host rather than the one
 * being fetched - the cookie silently went nowhere and every DM image came back 403.
 */
private fun mediaCookies(access: MediaAccess) = createClientPlugin("MediaCookies") {
    onRequest { request, _ ->
        val cookie = access.cookieHeaderFor(request.url.host)
        if (cookie.isNotEmpty()) request.header("Cookie", cookie)
    }
}
