package app.musicrant.core.platform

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
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.coroutines.delay
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVLayerVideoGravityResize
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetHTTPCookiesKey
import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSHTTPCookieDomain
import platform.Foundation.NSHTTPCookieName
import platform.Foundation.NSHTTPCookiePath
import platform.Foundation.NSHTTPCookieSecure
import platform.Foundation.NSHTTPCookieValue
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.playImmediatelyAtRate
import platform.AVFoundation.presentationSize
import platform.AVFoundation.rate
import platform.AVFoundation.seekToTime
import platform.AVFoundation.timeControlStatus
import platform.CoreGraphics.CGRectZero
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.NSObjectProtocol

@OptIn(ExperimentalForeignApi::class)
private class AvEngine(val player: AVPlayer, private val loop: Boolean) : VideoEngine {
    override var isPlaying by mutableStateOf(false)
    override var isBuffering by mutableStateOf(true)
    override var positionMs by mutableLongStateOf(0L)
    override var durationMs by mutableLongStateOf(0L)
    override var aspect by mutableFloatStateOf(0f)
    override var speed by mutableFloatStateOf(1f)
    private var ended = false

    val endObserver: NSObjectProtocol = NSNotificationCenter.defaultCenter.addObserverForName(
        name = AVPlayerItemDidPlayToEndTimeNotification,
        `object` = player.currentItem,
        queue = null,
    ) { _ ->
        if (loop) {
            player.seekToTime(kCMTimeZero.readValue())
            player.playImmediatelyAtRate(speed)
        } else {
            ended = true
            isPlaying = false
        }
    }

    fun tick() {
        val pos = CMTimeGetSeconds(player.currentTime())
        if (!pos.isNaN()) positionMs = (pos * 1000).toLong().coerceAtLeast(0)
        player.currentItem?.let { item ->
            val d = CMTimeGetSeconds(item.duration)
            if (!d.isNaN() && !d.isInfinite()) durationMs = (d * 1000).toLong()
            item.presentationSize.useContents { if (width > 0 && height > 0) aspect = (width / height).toFloat() }
        }
        isPlaying = player.timeControlStatus == AVPlayerTimeControlStatusPlaying
        isBuffering = player.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate ||
            (durationMs == 0L && !isPlaying)
    }

    override fun play() {
        if (ended) { seekTo(0); ended = false }
        player.playImmediatelyAtRate(speed)
        isPlaying = true
    }

    override fun pause() { player.pause(); isPlaying = false }

    override fun seekTo(ms: Long) {
        val t = CMTimeMakeWithSeconds(ms.coerceAtLeast(0) / 1000.0, 600)
        player.seekToTime(t, toleranceBefore = kCMTimeZero.readValue(), toleranceAfter = kCMTimeZero.readValue())
        positionMs = ms.coerceAtLeast(0)
        ended = false
    }

    override fun changeSpeed(speed: Float) {
        this.speed = speed
        if (player.rate != 0f) player.rate = speed
    }
}

/** A plain UIView whose AVPlayerLayer always matches its bounds. */
@OptIn(ExperimentalForeignApi::class)
private class PlayerLayerView(player: AVPlayer) : UIView(frame = CGRectZero.readValue()) {
    private val playerLayer = AVPlayerLayer.playerLayerWithPlayer(player).also {
        // Compose sizes this view to the clip's aspect ratio, so filling it doesn't distort.
        it.videoGravity = AVLayerVideoGravityResize
    }

    init {
        backgroundColor = UIColor.clearColor
        layer.addSublayer(playerLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberVideoEngine(source: String, autoPlay: Boolean, loop: Boolean, headers: Map<String, String>): VideoEngine {
    val engine = remember(source, headers) {
        // Play sound even with the silent switch on, like any video app.
        runCatching {
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
            AVAudioSession.sharedInstance().setActive(true, error = null)
        }
        val url = if (source.startsWith("/")) NSURL.fileURLWithPath(source) else NSURL.URLWithString(source)
        // DM media is only served with the CloudFront cookies: hand them to the asset's loader.
        val cookies = url?.host?.let { host -> cookiesFor(host, headers["Cookie"]) }.orEmpty()
        val item = url?.let {
            if (cookies.isEmpty()) AVPlayerItem(uRL = it)
            else AVPlayerItem(asset = AVURLAsset(uRL = it, options = mapOf<Any?, Any?>(AVURLAssetHTTPCookiesKey to cookies)))
        }
        AvEngine(AVPlayer(playerItem = item), loop).also { if (autoPlay) it.play() }
    }
    DisposableEffect(engine) {
        onDispose {
            engine.player.pause()
            NSNotificationCenter.defaultCenter.removeObserver(engine.endObserver)
            // Drop the item now: the player object itself lives until the Kotlin GC gets to
            // it, and would keep its decoded buffers until then.
            engine.player.replaceCurrentItemWithPlayerItem(null)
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

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VideoSurface(engine: VideoEngine, modifier: Modifier) {
    val player = (engine as AvEngine).player
    UIKitView(
        factory = { PlayerLayerView(player) },
        modifier = modifier,
        // Touches go to the Compose controls drawn over it, never to the native view.
        properties = UIKitInteropProperties(interactionMode = null),
    )
}

/** "a=1; b=2" as NSHTTPCookies for [host]. */
private fun cookiesFor(host: String, header: String?): List<NSHTTPCookie> =
    header.orEmpty().split(";").mapNotNull { part ->
        val eq = part.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        NSHTTPCookie.cookieWithProperties(
            mapOf<Any?, Any?>(
                NSHTTPCookieName to part.substring(0, eq).trim(),
                NSHTTPCookieValue to part.substring(eq + 1).trim(),
                NSHTTPCookieDomain to host,
                NSHTTPCookiePath to "/",
                NSHTTPCookieSecure to "TRUE",
            ),
        )
    }
