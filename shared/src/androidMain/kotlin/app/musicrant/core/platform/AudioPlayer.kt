package app.musicrant.core.platform

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

actual class AudioPlayer actual constructor() {
    private val _playingUrl = MutableStateFlow<String?>(null)
    actual val playingUrl: StateFlow<String?> = _playingUrl
    private var player: MediaPlayer? = null

    actual fun toggle(url: String) {
        if (_playingUrl.value == url) {
            stop()
            return
        }
        stop()
        _playingUrl.value = url
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build(),
            )
            setOnPreparedListener { it.start() }
            setOnCompletionListener { stop() }
            setOnErrorListener { _, _, _ -> stop(); true }
            runCatching {
                setDataSource(url)
                prepareAsync()
            }.onFailure { stop() }
        }
    }

    actual fun stop() {
        player?.runCatching { reset(); release() }
        player = null
        _playingUrl.value = null
    }

    actual fun release() = stop()
}
