package app.musicrant.data.search

import app.musicrant.data.catalog.ArtistSummary
import app.musicrant.data.catalog.EventSeriesSummary
import app.musicrant.data.catalog.EventSummary
import app.musicrant.data.catalog.MusicVideoSummary
import app.musicrant.data.catalog.PerformanceSummary
import app.musicrant.data.catalog.ProjectSummary
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.review.ReviewResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** Search surfaces: blended music, users, posts, plus the single-type pickers used by the
 * catalog-contribution forms (songs / artists / events / event series). */
class SearchApi(private val client: HttpClient) {

    suspend fun music(q: String, limit: Int = 20, offset: Int = 0): SearchPage<MusicSearchItem> =
        client.get("/search/music") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun users(q: String, limit: Int = 20, offset: Int = 0): SearchPage<UserSearchResult> =
        client.get("/search/users") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun reviews(q: String, limit: Int = 20, offset: Int = 0): SearchPage<ReviewResponse> =
        client.get("/search/reviews") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun songs(q: String, limit: Int = 20, offset: Int = 0): SearchPage<SongSummary> =
        client.get("/search/songs") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun projects(q: String, limit: Int = 20, offset: Int = 0): SearchPage<ProjectSummary> =
        client.get("/search/projects") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun musicVideos(q: String, limit: Int = 20, offset: Int = 0): SearchPage<MusicVideoSummary> =
        client.get("/search/music-videos") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun performances(q: String, limit: Int = 20, offset: Int = 0): SearchPage<PerformanceSummary> =
        client.get("/search/performances") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun artists(q: String, limit: Int = 20, offset: Int = 0): SearchPage<ArtistSummary> =
        client.get("/search/artists") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun events(q: String, limit: Int = 20, offset: Int = 0): SearchPage<EventSummary> =
        client.get("/search/events") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()

    suspend fun eventSeries(q: String, limit: Int = 20, offset: Int = 0): SearchPage<EventSeriesSummary> =
        client.get("/search/event-series") {
            parameter("q", q); parameter("limit", limit); parameter("offset", offset)
        }.body()
}
