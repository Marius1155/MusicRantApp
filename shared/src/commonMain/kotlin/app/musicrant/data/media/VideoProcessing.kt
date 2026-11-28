package app.musicrant.data.media

import app.musicrant.core.network.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import app.musicrant.core.media.compressForUpload
import app.musicrant.core.platform.deleteFile
import app.musicrant.core.platform.fileSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class StartVideoRequest(
    val token: String,
    val purpose: String,
    @SerialName("conversation_id") val conversationId: Long? = null,
)

@Serializable
data class VideoJob(
    val id: Long,
    val status: String,
    val url: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
)

/** Why a processed video can't be used; the message is the one to show. */
class VideoProcessingException(message: String) : Exception(message)

/**
 * Server-side processing of an uploaded clip (API /videos): transcode, poster, and for posts
 * NSFW frame moderation, which finishes before `ready`. A message or post is only sent once
 * its video is `ready`, so it is playable, and for posts already checked, the moment it appears.
 */
class VideoProcessing(private val client: HttpClient, private val s3: S3Uploader) {

    /**
     * Outlives any one screen: a video send/post keeps going if the user leaves the chat or the
     * composer while it's uploading or processing (it can take a minute).
     */
    val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Starts processing the upload [token] and suspends until it is ready; returns the job id. */
    suspend fun process(token: String, purpose: String, conversationId: Long? = null): VideoJob {
        var job: VideoJob = client.post("/videos") {
            setBody(StartVideoRequest(token, purpose, conversationId))
        }.body()
        var waited = 0L
        while (job.status == "processing") {
            if (waited >= MAX_WAIT_MS) throw VideoProcessingException("Processing the video is taking too long. Try again.")
            // Quick at first (short clips finish in ~15s), then easing off.
            val step = if (waited < 30_000) 2_000L else 5_000L
            delay(step)
            waited += step
            job = try {
                client.get("/videos/${job.id}").body()
            } catch (e: ApiException) {
                throw e
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                job // a dropped poll isn't fatal; ask again next round
            }
        }
        return when (job.status) {
            "ready" -> job
            "rejected" -> throw VideoProcessingException("This video can't be posted: it looks like it breaks the content rules.")
            // Moderation didn't answer, so the server refused it rather than post it unchecked.
            "unchecked" -> throw VideoProcessingException("We couldn't check this video right now. Try posting it again in a few minutes.")
            "too_long" -> throw VideoProcessingException("Videos can be up to a minute long. Trim it and try again.")
            else -> throw VideoProcessingException("That video couldn't be processed. Try a different clip.")
        }
    }

    /**
     * Starts getting a clip ready the moment it's attached, not when Send is pressed: shrink it
     * on the phone, upload it (via [sign], which mints the purpose's upload URL), and have the
     * server process it. By the time the user has typed their caption it's often done. Runs
     * in [backgroundScope]; [PreparedVideo.cancel] when the clip is removed or replaced.
     */
    fun prepare(
        path: String,
        purpose: String,
        conversationId: Long? = null,
        sign: suspend (size: Int) -> SignedVideoUpload,
    ): PreparedVideo {
        val stage = MutableStateFlow(VideoStage.Compressing)
        val job = backgroundScope.async(Dispatchers.Default) {
            // File to file to a streamed PUT: the clip is never in memory whole (D17).
            val small = compressForUpload(path)
            val ticket = try {
                val size = fileSize(small.path)
                if (size <= 0) throw VideoProcessingException("That video couldn't be read. Try a different clip.")
                if (size > Int.MAX_VALUE) throw VideoProcessingException("That video is too large.")
                stage.value = VideoStage.Uploading
                sign(size.toInt()).also { t ->
                    if (!t.alreadyStored) s3.uploadFile(t.url, t.headers, t.contentType, small.path)
                }
            } finally {
                if (small.isTemp) deleteFile(small.path)
            }
            stage.value = VideoStage.Processing
            process(ticket.token, purpose, conversationId).also { stage.value = VideoStage.Ready }
        }
        job.invokeOnCompletion { e -> if (e != null && e !is CancellationException) stage.value = VideoStage.Failed }
        return PreparedVideo(job, stage)
    }

    private companion object {
        const val MAX_WAIT_MS = 10 * 60_000L
    }
}

/** A presigned PUT for one video, whichever endpoint minted it. */
class SignedVideoUpload(
    val token: String,
    val url: String,
    val headers: Map<String, String>,
    val contentType: String,
    /** The server already has these bytes (DM de-dup): skip the PUT. */
    val alreadyStored: Boolean = false,
)

enum class VideoStage(val label: String) {
    Compressing("Preparing video…"),
    Uploading("Uploading video…"),
    Processing("Processing video…"),
    Ready("Ready"),
    Failed("Upload failed"),
}

/** A clip being compressed / uploaded / processed ahead of sending. */
class PreparedVideo(private val job: Deferred<VideoJob>, val stage: StateFlow<VideoStage>) {
    /** The processed clip; throws what went wrong (ApiException, VideoProcessingException, …). */
    suspend fun await(): VideoJob = job.await()
    fun cancel() = job.cancel()
}
