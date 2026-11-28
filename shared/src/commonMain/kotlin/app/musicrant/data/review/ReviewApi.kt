package app.musicrant.data.review

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody

/** Write + interaction paths for posts/reviews/replies. */
class ReviewApi(private val client: HttpClient) {

    suspend fun createReview(req: CreateReviewRequest): ReviewResponse =
        client.post("/reviews") { setBody(req) }.body()

    suspend fun createPost(req: CreatePostRequest): ReviewResponse =
        client.post("/posts") { setBody(req) }.body()

    suspend fun postMediaUploadUrl(req: PostMediaUploadRequest): PostMediaUploadResponse =
        client.post("/posts/media/upload-url") { setBody(req) }.body()

    suspend fun getReview(id: Long): ReviewResponse = client.get("/reviews/$id").body()

    suspend fun delete(id: Long) { client.delete("/reviews/$id") }

    suspend fun editPost(id: Long, req: EditPostRequest): ReviewResponse =
        client.patch("/posts/$id") { setBody(req) }.body()

    suspend fun editReview(id: Long, req: EditReviewRequest): ReviewResponse =
        client.patch("/reviews/$id") { setBody(req) }.body()

    suspend fun history(id: Long): ReviewHistoryResponse = client.get("/reviews/$id/history").body()

    suspend fun myReview(contentType: String, objectId: Long): MyReviewResponse =
        client.get("/objects/$contentType/$objectId/my-review").body()

    suspend fun songRanking(projectId: Long): SongRankingResponse =
        client.get("/projects/$projectId/song-ranking").body()

    suspend fun replies(id: Long, sort: String = "top", cursor: Int = 0, limit: Int = 20): RepliesResponse =
        client.get("/reviews/$id/replies") {
            parameter("sort", sort); parameter("cursor", cursor); parameter("limit", limit)
        }.body()

    suspend fun like(id: Long) { client.post("/reviews/$id/like") }
    suspend fun unlike(id: Long) { client.delete("/reviews/$id/like") }

    suspend fun repost(id: Long): ReviewResponse = client.post("/reviews/$id/repost").body()
    suspend fun unrepost(id: Long) { client.delete("/reviews/$id/repost") }

    suspend fun bookmark(id: Long) { client.post("/reviews/$id/bookmark") { setBody(BookmarkRequest()) } }
    suspend fun unbookmark(id: Long) { client.delete("/reviews/$id/bookmark") }

    suspend fun report(req: ReportRequest) { client.post("/reports") { setBody(req) } }
}
