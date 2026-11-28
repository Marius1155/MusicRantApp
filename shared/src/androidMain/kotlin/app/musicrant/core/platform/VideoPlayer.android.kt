package app.musicrant.core.platform

import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay
import java.io.File

private class ExoEngine(val player: ExoPlayer) : VideoEngine {
    override var isPlaying by mutableStateOf(false)
    override var isBuffering by mutableStateOf(true)
    override var positionMs by mutableLongStateOf(0L)
    override var durationMs by mutableLongStateOf(0L)
    override var aspect by mutableFloatStateOf(0f)
    override var speed by mutableFloatStateOf(1f)

    val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing; tick() }
        override fun onPlaybackStateChanged(state: Int) {
            isBuffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
            tick()
        }
        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width > 0 && size.height > 0) {
                // Media3 reports the stored size; pixelWidthHeightRatio covers anamorphic clips,
                // and the rotation is already applied by the time frames reach the TextureView.
                aspect = size.width * size.pixelWidthHeightRatio / size.height
            }
        }
    }

    fun tick() {
        // Fallback for the picture's shape: the track's own format, known before any frame.
        if (aspect == 0f) player.videoFormat?.let { f ->
            if (f.width > 0 && f.height > 0) {
                val rotated = f.rotationDegrees % 180 != 0
                aspect = if (rotated) f.height.toFloat() / f.width else f.width * f.pixelWidthHeightRatio / f.height
            }
        }
        positionMs = player.currentPosition.coerceAtLeast(0)
        durationMs = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0L
    }

    override fun play() {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
    }
    override fun pause() = player.pause()
    override fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)); positionMs = ms.coerceAtLeast(0) }
    override fun changeSpeed(speed: Float) { player.playbackParameters = PlaybackParameters(speed); this.speed = speed }
}

@Composable
actual fun rememberVideoEngine(source: String, autoPlay: Boolean, loop: Boolean, headers: Map<String, String>): VideoEngine {
    val context = LocalContext.current
    val engine = remember(source, headers) {
        val uri = if (source.startsWith("/")) Uri.fromFile(File(source)) else Uri.parse(source)
        // Requests carry [headers] (DM media is only served with the CloudFront cookies).
        val http = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
        val media = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
        ExoEngine(ExoPlayer.Builder(context).setMediaSourceFactory(media).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            playWhenReady = autoPlay
            prepare()
        })
    }
    DisposableEffect(engine) {
        engine.player.addListener(engine.listener)
        onDispose {
            engine.player.removeListener(engine.listener)
            engine.player.release()
        }
    }
    LaunchedEffect(engine) {
        while (true) {
            engine.tick()
            delay(if (engine.isPlaying) 100 else 300)
        }
    }
    return engine
}

@Composable
actual fun VideoSurface(engine: VideoEngine, modifier: Modifier) {
    val exo = (engine as ExoEngine).player
    // A TextureView (not a SurfaceView) so the picture follows Compose transforms: the viewer
    // drags, fades and scales the video while dismissing.
    AndroidView(
        factory = { ctx -> TextureView(ctx).also { exo.setVideoTextureView(it) } },
        modifier = modifier,
        onRelease = { exo.clearVideoTextureView(it) },
    )
}
