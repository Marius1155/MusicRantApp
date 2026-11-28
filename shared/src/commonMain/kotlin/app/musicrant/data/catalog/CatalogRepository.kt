package app.musicrant.data.catalog

import app.musicrant.data.review.ObjectReviewsResponse
import app.musicrant.data.review.ReviewFilters
import app.musicrant.data.search.BrowseResponse

class CatalogRepository(private val api: CatalogApi) {

    suspend fun browse(): BrowseResponse = api.browse()

    /** Loads the right detail endpoint for [contentType]; null if the type has no detail view. */
    suspend fun detail(contentType: String, id: Long): CatalogDetail? = when (contentType) {
        ContentType.PROJECTS -> CatalogDetail.Project(api.project(id))
        ContentType.SONGS -> CatalogDetail.Song(api.song(id))
        ContentType.ARTISTS -> CatalogDetail.Artist(api.artist(id))
        ContentType.MUSIC_VIDEOS -> CatalogDetail.MusicVideo(api.musicVideo(id))
        ContentType.PERFORMANCE_VIDEOS -> CatalogDetail.Performance(api.performance(id))
        ContentType.EVENTS -> CatalogDetail.Event(api.event(id))
        ContentType.EVENT_SERIES -> CatalogDetail.EventSeries(api.eventSeries(id))
        ContentType.COVERS -> CatalogDetail.Cover(api.cover(id))
        else -> null
    }

    // Related lists behind the detail pages' rails and their "see all" pages. Each keeps the
    // API's envelope so callers know the total, and so a rail can tell whether more exist.
    suspend fun projectMusicVideos(id: Long, limit: Int = 10, offset: Int = 0) =
        api.projectMusicVideos(id, limit, offset)
    suspend fun projectPerformances(id: Long, limit: Int = 10, offset: Int = 0) =
        api.projectPerformances(id, limit, offset)
    suspend fun artistProjects(
        artistId: Long,
        kind: String = "all",
        sort: String = "popular",
        exclude: Long? = null,
        limit: Int = 10,
        offset: Int = 0,
    ) = api.artistProjects(artistId, kind, sort, exclude, limit, offset)
    suspend fun artistSongs(artistId: Long, limit: Int = 12, offset: Int = 0) =
        api.artistSongs(artistId, limit = limit, offset = offset)
    suspend fun artistMusicVideos(artistId: Long, limit: Int = 10, offset: Int = 0) =
        api.artistMusicVideos(artistId, limit = limit, offset = offset)
    suspend fun artistPerformances(artistId: Long, limit: Int = 10, offset: Int = 0) =
        api.artistPerformances(artistId, limit = limit, offset = offset)
    suspend fun similarArtists(artistId: Long, limit: Int = 10, offset: Int = 0) =
        api.similarArtists(artistId, limit, offset)
    suspend fun musicVideoProjects(id: Long, limit: Int = 10, offset: Int = 0) =
        api.musicVideoProjects(id, limit, offset)
    suspend fun relatedMusicVideos(id: Long, limit: Int = 10, offset: Int = 0) =
        api.relatedMusicVideos(id, limit, offset)
    suspend fun performanceProjects(id: Long, limit: Int = 10, offset: Int = 0) =
        api.performanceProjects(id, limit, offset)
    suspend fun relatedPerformances(id: Long, limit: Int = 10, offset: Int = 0) =
        api.relatedPerformances(id, limit, offset)
    suspend fun eventSongs(id: Long, limit: Int = 12, offset: Int = 0) = api.eventSongs(id, limit, offset)
    suspend fun eventArtists(id: Long, limit: Int = 10, offset: Int = 0) = api.eventArtists(id, limit, offset)
    suspend fun eventPerformances(id: Long, limit: Int = 10, offset: Int = 0) =
        api.eventPerformances(id, limit, offset)
    suspend fun popularEvents(exclude: Long?, limit: Int = 10, offset: Int = 0) =
        api.popularEvents(exclude, limit, offset)
    suspend fun seriesEvents(seriesId: Long, exclude: Long? = null, limit: Int = 10, offset: Int = 0) =
        api.seriesEvents(seriesId, exclude, limit, offset)
    suspend fun seriesPerformances(seriesId: Long, limit: Int = 10, offset: Int = 0) =
        api.seriesPerformances(seriesId, limit, offset)
    suspend fun songMusicVideos(id: Long, limit: Int = 10, offset: Int = 0) = api.songMusicVideos(id, limit, offset)
    suspend fun songPerformances(id: Long, limit: Int = 10, offset: Int = 0) = api.songPerformances(id, limit, offset)
    suspend fun songVersions(id: Long, limit: Int = 12, offset: Int = 0) = api.songVersions(id, limit, offset)
    suspend fun genre(id: Long) = api.genre(id)
    suspend fun genreProjects(id: Long, limit: Int = 10, offset: Int = 0) = api.genreProjects(id, limit, offset)
    suspend fun genreSongs(id: Long, limit: Int = 12, offset: Int = 0) = api.genreSongs(id, limit, offset)
    suspend fun genreArtists(id: Long, limit: Int = 10, offset: Int = 0) = api.genreArtists(id, limit, offset)

    suspend fun objectReviews(
        contentType: String,
        objectId: Long,
        sort: String,
        cursor: Int,
        filters: ReviewFilters = ReviewFilters(),
    ): ObjectReviewsResponse = api.objectReviews(contentType, objectId, sort, cursor, filters = filters)
}
