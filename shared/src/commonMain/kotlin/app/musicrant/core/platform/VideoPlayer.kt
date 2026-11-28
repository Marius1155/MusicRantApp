package app.musicrant.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A native video player without native controls: the platform decodes and draws, and the app
 * draws its own controls on top (ui/components/VideoPlayer.kt). Every value is Compose state,
 * refreshed a few times a second while playing.
 */
interface VideoEngine {
    val isPlaying: Boolean
    val isBuffering: Boolean
    val positionMs: Long
    /** 0 until known. */
    val durationMs: Long
    /** width / height as displayed (rotation applied); 0 until known. */
    val aspect: Float
    val speed: Float

    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun changeSpeed(speed: Float)
}

/**
 * A player for [source]: an https URL, or an absolute local file path (a clip being edited or
 * previewed before upload). [headers] go on every HTTP request for it (DM media needs the
 * CloudFront cookies). Released when it leaves composition.
 */
@Composable
expect fun rememberVideoEngine(
    source: String,
    autoPlay: Boolean = true,
    loop: Boolean = true,
    headers: Map<String, String> = emptyMap(),
): VideoEngine

/** Where the engine draws, stretched to [modifier]; size it with [VideoEngine.aspect] to avoid distortion. */
@Composable
expect fun VideoSurface(engine: VideoEngine, modifier: Modifier)
