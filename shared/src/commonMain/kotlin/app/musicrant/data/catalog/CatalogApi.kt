package app.musicrant.data.catalog

import app.musicrant.data.review.ObjectReviewsResponse
import app.musicrant.data.review.ReviewFilters
import app.musicrant.data.search.BrowseResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter

/** Browse, the seven catalog detail endpoints, and per-object reviews. */
class CatalogApi(private val client: HttpClient) {

    suspend fun browse(): BrowseResponse = client.get("/browse").body()

    suspend fun project(id: Long): ProjectDetail = client.get("/projects/$id").body()
    suspend fun song(id: Long): SongDetail = client.get("/songs/$id").body()
    suspend fun genre(id: Long): GenreDetail = client.get("/genres/$id").body()
    suspend fun artist(id: Long): ArtistDetail = client.get("/artists/$id").body()
    suspend fun musicVideo(id: Long): MusicVideoDetail = client.get("/music-videos/$id").body()
    suspend fun performance(id: Long): PerformanceDetail = client.get("/performances/$id").body()
    suspend fun event(id: Long): EventDetail = client.get("/events/$id").body()
    suspend fun eventSeries(id: Long): EventSeriesDetail = client.get("/event-series/$id").body()
    suspend fun cover(id: Long): CoverDetail = client.get("/covers/$id").body()

    // Related lists behind the project page's bottom carousels.

    suspend fun projectMusicVideos(id: Long, limit: Int = 10, offset: Int = 0): PagedList<MusicVideoSummary> =
        client.get("/projects/$id/music-videos") { page(limit, offset) }.body()

    suspend fun projectPerformances(id: Long, limit: Int = 10, offset: Int = 0): PagedList<PerformanceSummary> =
        client.get("/projects/$id/performances") { page(limit, offset) }.body()

    /** Artist projects; the "More by this artist" rails call it with sort=popular + exclude. */
    suspend fun artistProjects(
        artistId: Long,
        kind: String = "all",
        sort: String = "popular",
        exclude: Long? = null,
        limit: Int = 10,
        offset: Int = 0,
    ): PagedList<ProjectSummary> = client.get("/artists/$artistId/projects") {
        parameter("kind", kind)
        parameter("sort", sort)
        page(limit, offset)
        exclude?.let { parameter("exclude", it) }
    }.body()

    suspend fun artistSongs(
        artistId: Long,
        sort: String = "popular",
        limit: Int = 20,
        offset: Int = 0,
    ): PagedList<SongSummary> = client.get("/artists/$artistId/songs") {
        parameter("sort", sort)
        page(limit, offset)
    }.body()

    suspend fun artistMusicVideos(
        artistId: Long,
        sort: String = "recent",
        limit: Int = 10,
        offset: Int = 0,
    ): PagedList<MusicVideoSummary> = client.get("/artists/$artistId/music-videos") {
        parameter("sort", sort)
        page(limit, offset)
    }.body()

    suspend fun artistPerformances(
        artistId: Long,
        sort: String = "recent",
        limit: Int = 10,
        offset: Int = 0,
    ): PagedList<PerformanceSummary> = client.get("/artists/$artistId/performances") {
        parameter("sort", sort)
        page(limit, offset)
    }.body()

    suspend fun similarArtists(artistId: Long, limit: Int = 10, offset: Int = 0): PagedList<ArtistSummary> =
        client.get("/artists/$artistId/similar") { page(limit, offset) }.body()

    suspend fun musicVideoProjects(id: Long, limit: Int = 10, offset: Int = 0): PagedList<ProjectSummary> =
        client.get("/music-videos/$id/projects") { page(limit, offset) }.body()

    suspend fun relatedMusicVideos(id: Long, limit: Int = 10, offset: Int = 0): PagedList<MusicVideoSummary> =
        client.get("/music-videos/$id/related-music-videos") { page(limit, offset) }.body()

    suspend fun performanceProjects(id: Long, limit: Int = 10, offset: Int = 0): PagedList<ProjectSummary> =
        client.get("/performances/$id/projects") { page(limit, offset) }.body()

    suspend fun relatedPerformances(id: Long, limit: Int = 10, offset: Int = 0): PagedList<PerformanceSummary> =
        client.get("/performances/$id/related-performances") { page(limit, offset) }.body()

    suspend fun eventSongs(id: Long, limit: Int = 20, offset: Int = 0): PagedList<SongSummary> =
        client.get("/events/$id/songs") { page(limit, offset) }.body()

    suspend fun eventArtists(id: Long, limit: Int = 20, offset: Int = 0): PagedList<ArtistSummary> =
        client.get("/events/$id/artists") { page(limit, offset) }.body()

    suspend fun eventPerformances(id: Long, limit: Int = 10, offset: Int = 0): PagedList<PerformanceSummary> =
        client.get("/events/$id/performances") { page(limit, offset) }.body()

    suspend fun popularEvents(exclude: Long? = null, limit: Int = 10, offset: Int = 0): PagedList<EventSummary> =
        client.get("/events") {
            page(limit, offset)
            exclude?.let { parameter("exclude", it) }
        }.body()

    suspend fun seriesEvents(
        seriesId: Long,
        exclude: Long? = null,
        limit: Int = 10,
        offset: Int = 0,
    ): PagedList<EventSummary> = client.get("/event-series/$seriesId/events") {
        page(limit, offset)
        exclude?.let { parameter("exclude", it) }
    }.body()

    suspend fun seriesPerformances(seriesId: Long, limit: Int = 10, offset: Int = 0): PagedList<PerformanceSummary> =
        client.get("/event-series/$seriesId/performances") { page(limit, offset) }.body()

    suspend fun songMusicVideos(id: Long, limit: Int = 10, offset: Int = 0): PagedList<MusicVideoSummary> =
        client.get("/songs/$id/music-videos") { page(limit, offset) }.body()

    suspend fun songPerformances(id: Long, limit: Int = 10, offset: Int = 0): PagedList<PerformanceSummary> =
        client.get("/songs/$id/performances") { page(limit, offset) }.body()

    suspend fun songVersions(id: Long, limit: Int = 12, offset: Int = 0): PagedList<SongSummary> =
        client.get("/songs/$id/versions") { page(limit, offset) }.body()

    suspend fun genreProjects(id: Long, limit: Int = 10, offset: Int = 0): PagedList<ProjectSummary> =
        client.get("/genres/$id/projects") { page(limit, offset) }.body()

    suspend fun genreSongs(id: Long, limit: Int = 12, offset: Int = 0): PagedList<SongSummary> =
        client.get("/genres/$id/songs") { page(limit, offset) }.body()

    suspend fun genreArtists(id: Long, limit: Int = 10, offset: Int = 0): PagedList<ArtistSummary> =
        client.get("/genres/$id/artists") { page(limit, offset) }.body()

    private fun HttpRequestBuilder.page(limit: Int, offset: Int) {
        parameter("limit", limit)
        parameter("offset", offset)
    }

    suspend fun objectReviews(
        contentType: String,
        objectId: Long,
        sort: String = "popular",
        cursor: Int = 0,
        limit: Int = 20,
        filters: ReviewFilters = ReviewFilters(),
    ): ObjectReviewsResponse =
        client.get("/objects/$contentType/$objectId/reviews") {
            parameter("sort", sort)
            parameter("cursor", cursor)
            parameter("limit", limit)
            if (filters.minStars > ReviewFilters.MIN) parameter("min_stars", filters.minStars)
            if (filters.maxStars < ReviewFilters.MAX) parameter("max_stars", filters.maxStars)
            filters.topics.forEach { parameter("topic", it) }
            if (filters.topics.isNotEmpty()) {
                if (filters.topicMinStars > ReviewFilters.MIN) parameter("topic_min_stars", filters.topicMinStars)
                if (filters.topicMaxStars < ReviewFilters.MAX) parameter("topic_max_stars", filters.topicMaxStars)
            }
            if (filters.followingOnly) parameter("following_only", true)
            if (filters.writtenOnly) parameter("written_only", true)
        }.body()
}
