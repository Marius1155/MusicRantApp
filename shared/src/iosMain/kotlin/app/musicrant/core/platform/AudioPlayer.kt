package app.musicrant.core.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSURL
import platform.darwin.NSObjectProtocol

actual class AudioPlayer actual constructor() {
    private val _playingUrl = MutableStateFlow<String?>(null)
    actual val playingUrl: StateFlow<String?> = _playingUrl
    private var player: AVPlayer? = null
    private var endObserver: NSObjectProtocol? = null

    actual fun toggle(url: String) {
        if (_playingUrl.value == url) {
            stop()
            return
        }
        stop()
        val nsUrl = NSURL.URLWithString(url) ?: return
        val item = AVPlayerItem(uRL = nsUrl)
        endObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = AVPlayerItemDidPlayToEndTimeNotification,
            `object` = item,
            queue = null,
        ) { _ -> stop() }
        player = AVPlayer(playerItem = item).also { it.play() }
        _playingUrl.value = url
    }

    actual fun stop() {
        player?.pause()
        player = null
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
        _playingUrl.value = null
    }

    actual fun release() = stop()
}
