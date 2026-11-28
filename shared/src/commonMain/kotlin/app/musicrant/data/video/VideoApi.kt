package app.musicrant.data.video

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody

/** Subscriber catalog contributions: resolve a YouTube link, then create a music video or
 * performance from the edited data (no extra quota). */
class VideoApi(private val client: HttpClient) {

    suspend fun resolve(url: String): YoutubeResolveResponse =
        client.post("/youtube/resolve") { setBody(YoutubeResolveRequest(url)) }.body()

    suspend fun createMusicVideo(req: MusicVideoCreateRequest): VideoCreateResponse =
        client.post("/music-videos") { setBody(req) }.body()

    suspend fun createPerformance(req: PerformanceCreateRequest): VideoCreateResponse =
        client.post("/performances") { setBody(req) }.body()
}

class VideoRepository(private val api: VideoApi) {
    suspend fun resolve(url: String) = api.resolve(url)
    suspend fun createMusicVideo(req: MusicVideoCreateRequest) = api.createMusicVideo(req)
    suspend fun createPerformance(req: PerformanceCreateRequest) = api.createPerformance(req)
}
