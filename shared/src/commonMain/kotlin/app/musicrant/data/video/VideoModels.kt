package app.musicrant.data.video

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class YoutubeResolveRequest(val url: String)

/** Import preview for a pasted YouTube link. [existingType]/[existingId] are set when the
 * video is already in the catalog, so the client links to it instead of re-adding. */
@Serializable
data class YoutubeResolveResponse(
    @SerialName("youtube_id") val youtubeId: String,
    @SerialName("youtube_url") val youtubeUrl: String,
    val title: String,
    @SerialName("channel_name") val channelName: String,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("duration_ms") val durationMs: Int,
    @SerialName("thumbnail_url") val thumbnailUrl: String,
    @SerialName("view_count") val viewCount: Long? = null,  // absent when the channel hides it
    @SerialName("existing_type") val existingType: String? = null,  // "music_video" | "performance"
    @SerialName("existing_id") val existingId: Long? = null,
)

@Serializable
data class MusicVideoCreateRequest(
    @SerialName("youtube_id") val youtubeId: String,
    @SerialName("youtube_url") val youtubeUrl: String,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("duration_ms") val durationMs: Int,
    @SerialName("song_ids") val songIds: List<Long>,
)

@Serializable
data class PerformanceCreateRequest(
    @SerialName("youtube_id") val youtubeId: String,
    @SerialName("youtube_url") val youtubeUrl: String,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("duration_ms") val durationMs: Int,
    @SerialName("song_ids") val songIds: List<Long>,
    @SerialName("artist_ids") val artistIds: List<Long>,
    @SerialName("event_id") val eventId: Long? = null,
    @SerialName("event_name") val eventName: String? = null,
    @SerialName("event_date") val eventDate: String? = null,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("event_location") val eventLocation: String? = null,
    @SerialName("event_series_id") val eventSeriesId: Long? = null,
    @SerialName("event_series_name") val eventSeriesName: String? = null,
)

/** Minimal create response; the id is what we navigate to. Other fields are ignored. */
@Serializable
data class VideoCreateResponse(
    val id: Long,
    val title: String = "",
)

/** Event/series types (server EventType enum values) with display labels for the picker. */
val EVENT_TYPES: List<Pair<String, String>> = listOf(
    "AWARD_SHOW" to "Award show",
    "TOUR" to "Tour",
    "FESTIVAL" to "Festival",
    "TV_SHOW" to "TV appearance",
    "LIVE_SESSION" to "Live session",
    "RESIDENCY" to "Residency",
    "OTHER" to "Other",
)
