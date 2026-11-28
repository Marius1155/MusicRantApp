package app.musicrant.data.feed

import app.musicrant.core.offline.OfflineCache
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

class FeedApi(private val client: HttpClient) {
    suspend fun feed(cursor: Int = 0, refresh: Boolean = false): FeedResponse =
        client.get("/feed") {
            parameter("cursor", cursor); parameter("refresh", refresh)
        }.body()

    suspend fun following(cursor: Long? = null, limit: Int = 20): FollowingFeedResponse =
        client.get("/feed/following") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()
}

/** First pages come through [cache]: shown from the last copy when offline (D18). */
class FeedRepository(private val api: FeedApi, private val cache: OfflineCache) {
    suspend fun feed(cursor: Int = 0, refresh: Boolean = false): FeedResponse =
        if (cursor == 0) cache.load("feed", FeedResponse.serializer()) { api.feed(0, refresh) }
        else api.feed(cursor, refresh)

    suspend fun following(cursor: Long? = null, limit: Int = 20): FollowingFeedResponse =
        if (cursor == null) cache.load("following", FollowingFeedResponse.serializer()) { api.following(null, limit) }
        else api.following(cursor, limit)
}
