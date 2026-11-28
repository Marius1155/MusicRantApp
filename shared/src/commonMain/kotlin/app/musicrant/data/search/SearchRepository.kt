package app.musicrant.data.search

import app.musicrant.data.catalog.ArtistSummary
import app.musicrant.data.catalog.CardData
import app.musicrant.data.catalog.EventSeriesSummary
import app.musicrant.data.catalog.EventSummary
import app.musicrant.data.catalog.MusicVideoSummary
import app.musicrant.data.catalog.PerformanceSummary
import app.musicrant.data.catalog.ProjectSummary
import app.musicrant.data.catalog.SongSummary
import app.musicrant.data.catalog.toCard
import app.musicrant.data.review.ReviewResponse
import kotlinx.coroutines.flow.StateFlow

/** A page of results plus whether the backend has more (has_more probe). */
data class Page<T>(val items: List<T>, val hasMore: Boolean)

class SearchRepository(
    private val api: SearchApi,
    private val history: SearchHistoryStore,
) {
    val recentQueries: StateFlow<List<String>> get() = history.recentQueries
    val recentObjects: StateFlow<List<CardData>> get() = history.recentObjects

    suspend fun searchMusic(q: String, offset: Int = 0): Page<CardData> {
        val page = api.music(q, offset = offset)
        return Page(page.items.mapNotNull { it.toCard() }, page.hasMore)
    }

    suspend fun searchUsers(q: String, offset: Int = 0): Page<UserSearchResult> {
        val page = api.users(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchPosts(q: String, offset: Int = 0): Page<ReviewResponse> {
        val page = api.reviews(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchSongs(q: String, offset: Int = 0): Page<SongSummary> {
        val page = api.songs(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchProjects(q: String, offset: Int = 0): Page<ProjectSummary> {
        val page = api.projects(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchMusicVideos(q: String, offset: Int = 0): Page<MusicVideoSummary> {
        val page = api.musicVideos(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchPerformances(q: String, offset: Int = 0): Page<PerformanceSummary> {
        val page = api.performances(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchArtists(q: String, offset: Int = 0): Page<ArtistSummary> {
        val page = api.artists(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchEvents(q: String, offset: Int = 0): Page<EventSummary> {
        val page = api.events(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    suspend fun searchEventSeries(q: String, offset: Int = 0): Page<EventSeriesSummary> {
        val page = api.eventSeries(q, offset = offset)
        return Page(page.items, page.hasMore)
    }

    fun recordQuery(q: String) = history.recordQuery(q)
    fun recordObject(card: CardData) = history.recordObject(card)
    fun refreshObjectImage(contentType: String, id: Long, imageUrl: String?) = history.refreshObjectImage(contentType, id, imageUrl)
    fun clearQueries() = history.clearQueries()
    fun clearObjects() = history.clearObjects()
}
