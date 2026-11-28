package app.musicrant.data.review

class ReviewRepository(private val api: ReviewApi) {

    suspend fun createReview(
        contentType: String,
        objectId: Long,
        stars: Double,
        title: String,
        text: String,
        subreviews: List<SubReviewItem>? = null,
        songRanking: List<Long>? = null,
    ): ReviewResponse = api.createReview(
        CreateReviewRequest(
            contentType = contentType,
            objectId = objectId,
            stars = stars,
            title = title.trim(),
            text = text.trim(),
            subreviews = subreviews?.takeIf { it.isNotEmpty() },
            songRanking = songRanking?.takeIf { it.isNotEmpty() },
        )
    )

    suspend fun songRanking(projectId: Long): SongRankingResponse = api.songRanking(projectId)

    /** Every live version of [reviewId]'s author's review of the same object, newest first. */
    suspend fun history(reviewId: Long): List<ReviewResponse> = api.history(reviewId).items

    suspend fun myReview(contentType: String, objectId: Long): MyReviewResponse = api.myReview(contentType, objectId)

    suspend fun createPost(
        text: String,
        ordering: List<OrderingItemReq>?,
        parentId: Long? = null,
        photos: List<String>? = null,
        video: String? = null,
        gif: GifRef? = null,
        videoJob: Long? = null,
        media: List<PostMediaIn>? = null,
    ): ReviewResponse =
        api.createPost(
            CreatePostRequest(
                text = text.trim(),
                parentId = parentId,
                ordering = ordering?.takeIf { it.isNotEmpty() },
                photos = photos?.takeIf { it.isNotEmpty() },
                video = video,
                videoJob = videoJob,
                gif = gif,
                media = media?.takeIf { it.isNotEmpty() },
            )
        )

    suspend fun postMediaUploadUrl(items: List<PostMediaUploadItem>): PostMediaUploadResponse =
        api.postMediaUploadUrl(PostMediaUploadRequest(items))

    suspend fun getReview(id: Long): ReviewResponse = api.getReview(id)

    suspend fun delete(id: Long) = api.delete(id)

    /** Posts and replies carry only text; a review can also retitle itself. */
    suspend fun edit(post: ReviewResponse, title: String, text: String): ReviewResponse =
        if (post.kind == "review") api.editReview(post.id, EditReviewRequest(title = title, text = text))
        else api.editPost(post.id, EditPostRequest(text = text))
    /** A post's or reply's text and, when [media] or [gif] is given, all its media. */
    suspend fun editPost(id: Long, text: String, media: List<PostMediaIn>? = null, gif: GifRef? = null): ReviewResponse =
        api.editPost(id, EditPostRequest(text = text, media = media, gif = gif))

    suspend fun replies(id: Long, sort: String, cursor: Int): RepliesResponse = api.replies(id, sort, cursor)

    suspend fun setLiked(id: Long, liked: Boolean) = if (liked) api.like(id) else api.unlike(id)
    suspend fun setBookmarked(id: Long, on: Boolean) = if (on) api.bookmark(id) else api.unbookmark(id)
    suspend fun repost(id: Long): ReviewResponse = api.repost(id)
    suspend fun unrepost(id: Long) = api.unrepost(id)

    suspend fun report(contentType: String, objectId: Long, reason: String) =
        api.report(ReportRequest(contentType, objectId, reason.trim()))
}
