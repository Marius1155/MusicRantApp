package app.musicrant.data.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The per-star breakdown, flattened on reviewable detail responses. */
interface DistributionHolder {
    val reviewsCount: Int
    val starAverage: Double
    val count05: Int
    val count1: Int
    val count15: Int
    val count2: Int
    val count25: Int
    val count3: Int
    val count35: Int
    val count4: Int
    val count45: Int
    val count5: Int
}

/** Buckets newest→highest for a histogram: 0.5★ .. 5★. */
fun DistributionHolder.buckets(): List<Int> =
    listOf(count05, count1, count15, count2, count25, count3, count35, count4, count45, count5)

/** One sub-rating category's aggregate (DEAFENING-contributed), for the category chart. */
@Serializable
data class CategoryRating(
    val topic: String,
    @SerialName("star_average") val starAverage: Double = 0.0,
    val count: Int = 0,
) {
    /** "VOCAL_PERFORMANCE" -> "Vocal Performance". */
    val label: String get() = topic.split('_').joinToString(" ") { w ->
        w.lowercase().replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class EventSeriesRef(
    val id: Long,
    val name: String,
    @SerialName("star_average") val starAverage: Double = 0.0,
    val picture: String? = null,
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

// Project

@Serializable
data class ProjectSongItem(
    val id: Long,
    val title: String,
    val length: Int = 0,
    val preview: String? = null,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("is_out") val isOut: Boolean = true,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("star_average") val starAverage: Double = 0.0,
    val artists: List<ArtistCredit> = emptyList(),
    val position: Int = 0,
    @SerialName("disc_number") val discNumber: Int = 1,
)

@Serializable
data class ProjectDetail(
    val id: Long,
    val title: String,
    val length: Int = 0,
    @SerialName("project_type") val projectType: String,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("record_label") val recordLabel: String? = null,
    @SerialName("number_of_songs") val numberOfSongs: Int = 0,
    @SerialName("expected_track_count") val expectedTrackCount: Int? = null,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
    val spotify: String? = null,
    @SerialName("apple_music") val appleMusic: String? = null,
    @SerialName("youtube_music") val youtubeMusic: String? = null,
    val tidal: String? = null,
    val deezer: String? = null,
    val soundcloud: String? = null,
    val bandcamp: String? = null,
    val genres: List<GenreRef> = emptyList(),
    val artists: List<ArtistCredit> = emptyList(),
    val songs: List<ProjectSongItem> = emptyList(),
    val covers: List<CoverRef> = emptyList(),
    val categories: List<CategoryRating> = emptyList(),
    /** False while the artwork job still hasn't run for this album; see [coverPending]. */
    @SerialName("cover_lookup_done") val coverLookupDone: Boolean = false,
) : DistributionHolder {
    /**
     * Artwork is on its way: nothing to show yet, but nobody has looked either. Distinct from
     * an album we've checked and found no art for, which is a real gap a user can fill.
     */
    val coverPending: Boolean get() = covers.isEmpty() && !coverLookupDone

    /** Only offer "add a cover" once the automatic lookup has had its turn. */
    val canAddCover: Boolean get() = coverLookupDone
}

// Song

/**
 * A song's own page. Songs carry no artwork or colors of their own, so [cover] is the primary
 * cover of the release it's best known from — the page's art and palette both come from it.
 */
@Serializable
data class SongDetail(
    val id: Long,
    val title: String,
    val length: Int = 0,
    val preview: String? = null,
    @SerialName("release_date") val releaseDate: String,
    @SerialName("is_out") val isOut: Boolean = true,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
    val artists: List<ArtistCredit> = emptyList(),
    val genres: List<GenreRef> = emptyList(),
    val cover: CoverRef? = null,
    val projects: List<ProjectSummary> = emptyList(),
    val categories: List<CategoryRating> = emptyList(),
    /** Other recordings of the same MusicBrainz work: live takes, edits, remixes, covers.
     *  Empty for the ~4 in 5 songs MusicBrainz gives no work, so the section just hides. */
    @SerialName("alternative_versions") val alternativeVersions: List<SongSummary> = emptyList(),
) : DistributionHolder

// Genre

@Serializable
data class GenreDetail(
    val id: Long,
    val title: String,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("featured_message") val featuredMessage: String = "",
)

// Music video

@Serializable
data class MusicVideoDetail(
    val id: Long,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    val length: Int = 0,
    @SerialName("number_of_songs") val numberOfSongs: Int = 0,
    @SerialName("youtube_id") val youtubeId: String? = null,
    val youtube: String = "",
    val thumbnail: String? = null,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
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
    val songs: List<SongSummary> = emptyList(),
    val categories: List<CategoryRating> = emptyList(),
) : DistributionHolder, ColorsHolder

// Performance

@Serializable
data class PerformanceDetail(
    val id: Long,
    val title: String,
    @SerialName("release_date") val releaseDate: String,
    val length: Int = 0,
    @SerialName("number_of_songs") val numberOfSongs: Int = 0,
    @SerialName("youtube_id") val youtubeId: String? = null,
    val youtube: String = "",
    val thumbnail: String? = null,
    @SerialName("event_id") val eventId: Long? = null,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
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
    val performers: List<ArtistRef> = emptyList(),
    val event: EventRef? = null,
    val songs: List<SongSummary> = emptyList(),
    val categories: List<CategoryRating> = emptyList(),
) : DistributionHolder, ColorsHolder

// Event

@Serializable
data class EventDetail(
    val id: Long,
    val name: String,
    @SerialName("event_type") val eventType: String,
    val date: String? = null,
    val location: String? = null,
    val picture: String? = null,
    @SerialName("is_one_time") val isOneTime: Boolean = false,
    @SerialName("series_id") val seriesId: Long? = null,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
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
    val series: EventSeriesRef? = null,
    val categories: List<CategoryRating> = emptyList(),
) : DistributionHolder, ColorsHolder

// Event series (not reviewable)

@Serializable
data class EventSeriesDetail(
    val id: Long,
    val name: String,
    @SerialName("series_type") val seriesType: String,
    val description: String = "",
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

// Artist (not reviewable)

@Serializable
data class ArtistDetail(
    val id: Long,
    val name: String,
    val picture: String = "",
    val bio: String = "",
    val pronouns: String = "",
    val birthdate: String? = null,
    val origin: String = "",
    val gender: String? = null,
    val wikipedia: String? = null,
    @SerialName("star_average") val starAverage: Double = 0.0,
    // Per-category averages behind the artist page's stat grid.
    @SerialName("projects_star_average") val projectsStarAverage: Double = 0.0,
    @SerialName("songs_star_average") val songsStarAverage: Double = 0.0,
    @SerialName("music_videos_star_average") val musicVideosStarAverage: Double = 0.0,
    @SerialName("performances_star_average") val performancesStarAverage: Double = 0.0,
    @SerialName("covers_star_average") val coversStarAverage: Double = 0.0,
    val website: String? = null,
    val facebook: String? = null,
    val instagram: String? = null,
    val twitter: String? = null,
    val tiktok: String? = null,
    @SerialName("youtube_channel") val youtubeChannel: String? = null,
    val spotify: String? = null,
    @SerialName("apple_music") val appleMusic: String? = null,
    @SerialName("youtube_music") val youtubeMusic: String? = null,
    val tidal: String? = null,
    val deezer: String? = null,
    val soundcloud: String? = null,
    val bandcamp: String? = null,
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
    val genres: List<GenreRef> = emptyList(),
) : ColorsHolder

// Cover

@Serializable
data class CoverDetail(
    val id: Long,
    val image: String,
    val position: Int = 0,
    @SerialName("reviews_count") override val reviewsCount: Int = 0,
    @SerialName("star_average") override val starAverage: Double = 0.0,
    @SerialName("reviews_count_0_5") override val count05: Int = 0,
    @SerialName("reviews_count_1") override val count1: Int = 0,
    @SerialName("reviews_count_1_5") override val count15: Int = 0,
    @SerialName("reviews_count_2") override val count2: Int = 0,
    @SerialName("reviews_count_2_5") override val count25: Int = 0,
    @SerialName("reviews_count_3") override val count3: Int = 0,
    @SerialName("reviews_count_3_5") override val count35: Int = 0,
    @SerialName("reviews_count_4") override val count4: Int = 0,
    @SerialName("reviews_count_4_5") override val count45: Int = 0,
    @SerialName("reviews_count_5") override val count5: Int = 0,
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
    val project: ProjectRef? = null,
    val categories: List<CategoryRating> = emptyList(),
) : DistributionHolder, ColorsHolder
