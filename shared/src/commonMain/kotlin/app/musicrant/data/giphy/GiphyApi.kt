package app.musicrant.data.giphy

import app.musicrant.core.network.ExternalHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One GIF ready to send: its Giphy id, a URL and its pixel size (sent with the GIF message). */
data class GifItem(
    val url: String,
    val width: Int,
    val height: Int,
    val id: String = url,
    /** A few-frame version for grids of many GIFs; null when Giphy didn't list one. */
    val previewUrl: String? = null,
)

/** One page of trending/search results; [nextOffset] is null once Giphy has no more. */
data class GifPage(val items: List<GifItem>, val nextOffset: Int?)

@Serializable
private data class GiphyResponse(val data: List<GiphyGif> = emptyList(), val pagination: GiphyPagination? = null)

@Serializable
private data class GiphyPagination(
    @SerialName("total_count") val totalCount: Int = 0,
    val count: Int = 0,
    val offset: Int = 0,
)

@Serializable
private data class GiphyGif(val id: String, val images: GiphyImages)

@Serializable
private data class GiphyImages(
    @SerialName("fixed_width") val fixedWidth: GiphyImage? = null,
    @SerialName("fixed_width_downsampled") val fixedWidthDownsampled: GiphyImage? = null,
    val downsized: GiphyImage? = null,
    val original: GiphyImage? = null,
)

@Serializable
private data class GiphyImage(val url: String = "", val width: String = "0", val height: String = "0")

private fun GiphyImage.toItem(id: String): GifItem? =
    if (url.isBlank()) null else GifItem(url, width.toIntOrNull() ?: 0, height.toIntOrNull() ?: 0, id)

class GiphyApi(private val external: ExternalHttpClient) {
    private val base = "https://api.giphy.com/v1/gifs"

    suspend fun trending(offset: Int = 0, limit: Int = PAGE): GifPage = fetch("$base/trending", offset, limit, null)

    suspend fun search(query: String, offset: Int = 0, limit: Int = PAGE): GifPage = fetch("$base/search", offset, limit, query)

    private suspend fun fetch(url: String, offset: Int, limit: Int, query: String?): GifPage {
        if (!GiphyConfig.isConfigured) return GifPage(emptyList(), null)
        val resp: GiphyResponse = external.client.get(url) {
            parameter("api_key", GiphyConfig.API_KEY)
            parameter("limit", limit)
            parameter("offset", offset)
            parameter("rating", "pg-13")
            query?.let { parameter("q", it) }
        }.body()
        val items = resp.data.mapNotNull { gif ->
            (gif.images.fixedWidth ?: gif.images.downsized ?: gif.images.original)?.toItem(gif.id)
                ?.copy(previewUrl = gif.images.fixedWidthDownsampled?.url?.takeIf { it.isNotBlank() })
        }
        // Advance by what Giphy returned (not by `limit`): it can return fewer than asked.
        // Its API caps offsets at 4999, so stop there too.
        val next = offset + resp.data.size
        val total = resp.pagination?.totalCount ?: 0
        val more = resp.data.isNotEmpty() && next < MAX_OFFSET && (total == 0 || next < total)
        return GifPage(items, if (more) next else null)
    }

    private companion object {
        const val PAGE = 30
        const val MAX_OFFSET = 4999
    }
}

class GiphyRepository(private val api: GiphyApi) {
    suspend fun trending(offset: Int = 0) = api.trending(offset)
    suspend fun search(query: String, offset: Int = 0) = api.search(query, offset)
}
