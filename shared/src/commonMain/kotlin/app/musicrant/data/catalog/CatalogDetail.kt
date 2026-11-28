package app.musicrant.data.catalog

/** One loaded detail payload, tagged by type, for the detail screen to render. */
sealed interface CatalogDetail {
    data class Project(val data: ProjectDetail) : CatalogDetail
    data class Song(val data: SongDetail) : CatalogDetail
    data class Artist(val data: ArtistDetail) : CatalogDetail
    data class MusicVideo(val data: MusicVideoDetail) : CatalogDetail
    data class Performance(val data: PerformanceDetail) : CatalogDetail
    data class Event(val data: EventDetail) : CatalogDetail
    data class EventSeries(val data: EventSeriesDetail) : CatalogDetail
    data class Cover(val data: CoverDetail) : CatalogDetail
}

/** (content type, id, picture) of what this page shows: the picture its cards should carry. */
fun CatalogDetail.cardImage(): Triple<String, Long, String?> = when (this) {
    is CatalogDetail.Project -> Triple(ContentType.PROJECTS, data.id, data.covers.minByOrNull { it.position }?.image)
    is CatalogDetail.Song -> Triple(ContentType.SONGS, data.id, data.cover?.image)
    is CatalogDetail.Artist -> Triple(ContentType.ARTISTS, data.id, data.picture.takeIf { it.isNotBlank() })
    is CatalogDetail.MusicVideo -> Triple(ContentType.MUSIC_VIDEOS, data.id, data.thumbnail)
    is CatalogDetail.Performance -> Triple(ContentType.PERFORMANCE_VIDEOS, data.id, data.thumbnail)
    is CatalogDetail.Event -> Triple(ContentType.EVENTS, data.id, data.picture)
    is CatalogDetail.EventSeries -> Triple(ContentType.EVENT_SERIES, data.id, data.picture)
    is CatalogDetail.Cover -> Triple(ContentType.COVERS, data.id, data.image)
}
