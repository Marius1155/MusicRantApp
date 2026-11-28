package app.musicrant.data.giphy

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SavedGif(
    val id: Long,
    @SerialName("giphy_id") val giphyId: String,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("list_ids") val listIds: List<Long> = emptyList(),
) {
    fun toItem() = GifItem(url, width, height, giphyId)
}

@Serializable
data class SavedGifsPage(
    val items: List<SavedGif> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null,
)

@Serializable
data class GifList(
    val id: Long,
    val name: String,
    val count: Int = 0,
    @SerialName("preview_urls") val previewUrls: List<String> = emptyList(),
)

@Serializable
private data class GifListsResponse(val items: List<GifList> = emptyList())

@Serializable
private data class SaveGifRequest(
    @SerialName("giphy_id") val giphyId: String,
    val url: String,
    val width: Int,
    val height: Int,
    @SerialName("list_ids") val listIds: List<Long>? = null,
)

@Serializable
private data class SetListsRequest(@SerialName("list_ids") val listIds: List<Long>)

@Serializable
private data class ListNameRequest(val name: String)

/**
 * The user's saved GIFs and the lists they sort them into (API /gifs/...). Stored on the
 * account, so they follow it to another phone.
 */
class GifLibrary(private val client: HttpClient) {
    suspend fun saved(listId: Long? = null, cursor: Long? = null): SavedGifsPage =
        client.get("/gifs/saved") {
            listId?.let { parameter("list_id", it) }
            cursor?.let { parameter("cursor", it) }
        }.body()

    /** This GIF's saved entry, or null if the user hasn't saved it. */
    suspend fun savedByGiphyId(giphyId: String): SavedGif? =
        client.get("/gifs/saved") { parameter("giphy_id", giphyId) }.body<SavedGifsPage>().items.firstOrNull()

    /** Saves (idempotent); [listIds] non-null puts it in exactly those lists. */
    suspend fun save(gif: GifItem, listIds: List<Long>? = null): SavedGif =
        client.post("/gifs/saved") { setBody(SaveGifRequest(gif.id, gif.url, gif.width, gif.height, listIds)) }.body()

    suspend fun setLists(savedId: Long, listIds: List<Long>): SavedGif =
        client.put("/gifs/saved/$savedId/lists") { setBody(SetListsRequest(listIds)) }.body()

    suspend fun unsave(savedId: Long) { client.delete("/gifs/saved/$savedId") }

    suspend fun lists(): List<GifList> = client.get("/gifs/lists").body<GifListsResponse>().items

    suspend fun createList(name: String): GifList = client.post("/gifs/lists") { setBody(ListNameRequest(name)) }.body()

    suspend fun renameList(id: Long, name: String): GifList = client.patch("/gifs/lists/$id") { setBody(ListNameRequest(name)) }.body()

    suspend fun deleteList(id: Long) { client.delete("/gifs/lists/$id") }
}

/**
 * The Giphy id inside a Giphy media URL, e.g. media1.giphy.com/media/<id>/200w.gif,
 * media.giphy.com/media/v1.<token>/<id>/giphy.gif or i.giphy.com/<id>.gif. Null for anything
 * that isn't a Giphy link, so only those offer "Save GIF".
 */
fun giphyIdFromUrl(url: String): String? {
    val rest = url.substringAfter("://", "")
    val host = rest.substringBefore('/').lowercase()
    if (!url.startsWith("https://") || !(host == "giphy.com" || host.endsWith(".giphy.com"))) return null
    val parts = rest.substringAfter('/', "").substringBefore('?').split('/').filter { it.isNotEmpty() }
    val id = when {
        parts.size >= 2 && parts[0] == "media" -> parts[parts.size - 2].takeIf { parts.size >= 3 } ?: parts[1]
        parts.size == 1 -> parts[0].substringBeforeLast('.')
        else -> null
    }
    return id?.takeIf { it.isNotBlank() && it.length <= 64 && !it.startsWith("v1.") }
}
