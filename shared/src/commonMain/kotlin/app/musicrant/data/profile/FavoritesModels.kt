package app.musicrant.data.profile

import app.musicrant.data.catalog.ContentType
import app.musicrant.data.review.OrderingObject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One favourite on a profile: the object and where it ranks (1 = their number one). */
@Serializable
data class FavoriteItem(
    @SerialName("object_id") val objectId: Long,
    val rank: Int = 0,
    val `object`: OrderingObject,
)

/** One category of a profile's favourites, in rank order. The server only sends non-empty ones. */
@Serializable
data class FavoriteCategory(
    @SerialName("content_type") val contentType: String,
    val items: List<FavoriteItem> = emptyList(),
)

@Serializable
data class SetFavoritesRequest(@SerialName("object_ids") val objectIds: List<Long>)

/**
 * The categories a member can pick favourites in, in the order a profile shows them.
 * [label] names the tab; [noun] completes "…'s favorite ___" on the shared image.
 */
enum class FavoriteKind(val contentType: String, val label: String, val noun: String) {
    Artists(ContentType.ARTISTS, "Artists", "artists"),
    Projects(ContentType.PROJECTS, "Albums", "albums"),
    Songs(ContentType.SONGS, "Songs", "songs"),
    MusicVideos(ContentType.MUSIC_VIDEOS, "Music videos", "music videos"),
    Performances(ContentType.PERFORMANCE_VIDEOS, "Performances", "performances"),
    Covers(ContentType.COVERS, "Covers", "album covers"),
    Events(ContentType.EVENTS, "Events", "events");

    /** Video stills are 16:9; everything else is square. */
    val wide: Boolean get() = this == MusicVideos || this == Performances

    companion object {
        const val MAX = 10
        fun of(contentType: String) = entries.firstOrNull { it.contentType == contentType }
    }
}
