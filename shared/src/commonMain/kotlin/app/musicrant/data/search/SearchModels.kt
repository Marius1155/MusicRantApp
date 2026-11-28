package app.musicrant.data.search

import app.musicrant.data.catalog.ArtistSummary
import app.musicrant.data.catalog.EventSeriesSummary
import app.musicrant.data.catalog.EventSummary
import app.musicrant.data.catalog.MusicVideoSummary
import app.musicrant.data.catalog.PerformanceSummary
import app.musicrant.data.catalog.ProjectSummary
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.review.ReviewResponse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SearchPage<T>(
    val items: List<T> = emptyList(),
    val limit: Int = 20,
    val offset: Int = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
)

/** One blended music result; `type` is the content_type and exactly one payload is set. */
@Serializable
data class MusicSearchItem(
    val type: String,
    val song: SongSummary? = null,
    val project: ProjectSummary? = null,
    val artist: ArtistSummary? = null,
    @SerialName("music_video") val musicVideo: MusicVideoSummary? = null,
    val performance: PerformanceSummary? = null,
    val event: EventSummary? = null,
    @SerialName("event_series") val eventSeries: EventSeriesSummary? = null,
)

@Serializable
data class UserSearchResult(
    val id: Long,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_picture") val profilePicture: String? = null,
    val bio: String = "",
    @SerialName("followers_count") val followersCount: Int = 0,
)

// Browse

@Serializable
data class BrowseEntry(
    @SerialName("content_type") val contentType: String,
    @SerialName("featured_message") val featuredMessage: String? = null,
    val song: SongSummary? = null,
    val project: ProjectSummary? = null,
    val artist: ArtistSummary? = null,
    @SerialName("music_video") val musicVideo: MusicVideoSummary? = null,
    val performance: PerformanceSummary? = null,
    val event: EventSummary? = null,
    @SerialName("event_series") val eventSeries: EventSeriesSummary? = null,
)

@Serializable
data class BrowseResponse(
    val featured: List<BrowseEntry> = emptyList(),
    val popular: List<BrowseEntry> = emptyList(),
    @SerialName("hot_posts") val hotPosts: List<ReviewResponse> = emptyList(),
)
