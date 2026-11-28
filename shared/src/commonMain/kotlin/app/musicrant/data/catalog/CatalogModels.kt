package app.musicrant.data.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Types whose JSON flattens the 12 color fields at the top level (API inheritance).
 * Implementers declare the 12 @SerialName fields; [colors] bundles them.
 */
interface ColorsHolder {
    val primaryLight: String
    val primaryDark: String
    val secondaryLight: String
    val secondaryDark: String
    val primaryLightText: String
    val primaryLightStar: String
    val primaryDarkText: String
    val primaryDarkStar: String
    val secondaryLightText: String
    val secondaryLightStar: String
    val secondaryDarkText: String
    val secondaryDarkStar: String
}

fun ColorsHolder.colors(): Colors12 = Colors12(
    primaryLight, primaryDark, secondaryLight, secondaryDark,
    primaryLightText, primaryLightStar, primaryDarkText, primaryDarkStar,
    secondaryLightText, secondaryLightStar, secondaryDarkText, secondaryDarkStar,
)

/** The API's `Paginated[T]` envelope (items + total/limit/offset). */
@Serializable
data class PagedList<T>(
    val items: List<T> = emptyList(),
    val total: Int = 0,
    val limit: Int = 20,
    val offset: Int = 0,
)

// Light refs

@Serializable
data class GenreRef(val id: Long, val title: String)

@Serializable
data class ArtistRef(val id: Long, val name: String)

@Serializable
data class ArtistCredit(val id: Long, val name: String, val position: Int = 0)

@Serializable
data class EventRef(val id: Long, val name: String, val date: String? = null)

@Serializable
data class ProjectRef(
    val id: Long,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    val artists: List<ArtistRef> = emptyList(),
)

@Serializable
data class CoverRef(
    val id: Long,
    val image: String,
    val position: Int = 0,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder

// Card summaries

@Serializable
data class SongSummary(
    val id: Long,
    val title: String,
    val length: Int = 0,
    val preview: String? = null,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("is_out") val isOut: Boolean = true,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    val artists: List<ArtistCredit> = emptyList(),
    @SerialName("top_genre") val topGenre: GenreRef? = null,
    // Songs have no detail view; this is the project (most songs) to open instead.
    @SerialName("project_id") val projectId: Long? = null,
    // The best project's primary cover (image + colors), so a song can borrow its art.
    val cover: CoverRef? = null,
)

@Serializable
data class ProjectSummary(
    val id: Long,
    val title: String,
    @SerialName("project_type") val projectType: String,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    val artists: List<ArtistRef> = emptyList(),
    val cover: CoverRef? = null,
)

@Serializable
data class ArtistSummary(
    val id: Long,
    val name: String,
    val picture: String = "",
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder

@Serializable
data class MusicVideoSummary(
    val id: Long,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    val length: Int = 0,
    @SerialName("number_of_songs") val numberOfSongs: Int = 0,
    val thumbnail: String? = null,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder

@Serializable
data class PerformanceSummary(
    val id: Long,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    val length: Int = 0,
    @SerialName("number_of_songs") val numberOfSongs: Int = 0,
    val thumbnail: String? = null,
    @SerialName("event_id") val eventId: Long? = null,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder

@Serializable
data class EventSummary(
    val id: Long,
    val name: String,
    @SerialName("event_type") val eventType: String,
    val date: String? = null,
    val location: String? = null,
    val picture: String? = null,
    @SerialName("is_one_time") val isOneTime: Boolean = false,
    @SerialName("series_id") val seriesId: Long? = null,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder

@Serializable
data class EventSeriesSummary(
    val id: Long,
    val name: String,
    @SerialName("series_type") val seriesType: String,
    val picture: String? = null,
    @SerialName("star_average") val starAverage: Double = 0.0,
    @SerialName("primary_color_light") override val primaryLight: String,
    @SerialName("primary_color_dark") override val primaryDark: String,
    @SerialName("secondary_color_light") override val secondaryLight: String,
    @SerialName("secondary_color_dark") override val secondaryDark: String,
    @SerialName("primary_color_light_text") override val primaryLightText: String,
    @SerialName("primary_color_light_star") override val primaryLightStar: String,
    @SerialName("primary_color_dark_text") override val primaryDarkText: String,
    @SerialName("primary_color_dark_star") override val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") override val secondaryLightText: String,
    @SerialName("secondary_color_light_star") override val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") override val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") override val secondaryDarkStar: String,
) : ColorsHolder
