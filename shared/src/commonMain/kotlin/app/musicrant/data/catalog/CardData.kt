package app.musicrant.data.catalog

import app.musicrant.data.search.BrowseEntry
import app.musicrant.data.search.MusicSearchItem
import kotlinx.serialization.Serializable

/**
 * Normalized card used by every list/grid and stored as a "recently viewed" entry.
 * Serializable so the history cache can persist it without re-fetching.
 */
@Serializable
data class CardData(
    val contentType: String,
    val id: Long,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String? = null,
    val starAverage: Double? = null,
    val reviewCount: Int? = null,
    val colors: Colors12? = null,
    /** For songs (no detail view): the project to open when tapped. */
    val projectId: Long? = null,
) {
    val reviewable: Boolean get() = contentType in ContentType.REVIEWABLE
}

private fun artistNames(names: List<String>): String =
    names.filter { it.isNotBlank() }.joinToString(", ")

fun SongSummary.toCard() = CardData(
    contentType = ContentType.SONGS,
    id = id,
    title = title,
    subtitle = artistNames(artists.map { it.name }).ifBlank { "Song" },
    imageUrl = cover?.image,
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = cover?.colors(),
    projectId = projectId,
)

fun ProjectSummary.toCard() = CardData(
    contentType = ContentType.PROJECTS,
    id = id,
    title = title,
    subtitle = listOfNotNull(projectType.replaceFirstChar { it.uppercase() }, artistNames(artists.map { it.name }).ifBlank { null })
        .joinToString(" · "),
    imageUrl = cover?.image,
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = cover?.colors(),
)

fun ArtistSummary.toCard() = CardData(
    contentType = ContentType.ARTISTS,
    id = id,
    title = name,
    subtitle = "Artist",
    imageUrl = picture.ifBlank { null },
    starAverage = starAverage,
    colors = colors(),
)

fun MusicVideoSummary.toCard() = CardData(
    contentType = ContentType.MUSIC_VIDEOS,
    id = id,
    title = title,
    subtitle = "Music video",
    imageUrl = thumbnail,
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = colors(),
)

fun PerformanceSummary.toCard() = CardData(
    contentType = ContentType.PERFORMANCE_VIDEOS,
    id = id,
    title = title,
    subtitle = "Performance",
    imageUrl = thumbnail,
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = colors(),
)

fun EventSummary.toCard() = CardData(
    contentType = ContentType.EVENTS,
    id = id,
    title = name,
    subtitle = listOfNotNull(location, date).joinToString(" · ").ifBlank { "Event" },
    imageUrl = picture?.ifBlank { null },
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = colors(),
)

fun EventSeriesSummary.toCard() = CardData(
    contentType = ContentType.EVENT_SERIES,
    id = id,
    title = name,
    subtitle = "Event series",
    imageUrl = picture?.ifBlank { null },
    starAverage = starAverage,
    colors = colors(),
)

fun CoverRef.toCard(projectTitle: String? = null) = CardData(
    contentType = ContentType.COVERS,
    id = id,
    title = projectTitle ?: "Cover",
    subtitle = "Cover art",
    imageUrl = image,
    starAverage = starAverage,
    reviewCount = reviewsCount,
    colors = colors(),
)

fun MusicSearchItem.toCard(): CardData? = when (type) {
    ContentType.SONGS -> song?.toCard()
    ContentType.PROJECTS -> project?.toCard()
    ContentType.ARTISTS -> artist?.toCard()
    ContentType.MUSIC_VIDEOS -> musicVideo?.toCard()
    ContentType.PERFORMANCE_VIDEOS -> performance?.toCard()
    ContentType.EVENTS -> event?.toCard()
    ContentType.EVENT_SERIES -> eventSeries?.toCard()
    else -> null
}

fun BrowseEntry.toCard(): CardData? = when (contentType) {
    ContentType.SONGS -> song?.toCard()
    ContentType.PROJECTS -> project?.toCard()
    ContentType.ARTISTS -> artist?.toCard()
    ContentType.MUSIC_VIDEOS -> musicVideo?.toCard()
    ContentType.PERFORMANCE_VIDEOS -> performance?.toCard()
    ContentType.EVENTS -> event?.toCard()
    ContentType.EVENT_SERIES -> eventSeries?.toCard()
    else -> null
}
