package app.musicrant.core.platform

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAsset
import platform.AVFoundation.AVAssetExportPresetHighestQuality
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVMutableVideoCompositionInstruction
import platform.AVFoundation.AVMutableVideoCompositionLayerInstruction
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.videoComposition
import platform.AVFoundation.duration
import platform.AVFoundation.naturalSize
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.tracksWithMediaType
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGAffineTransformConcat
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGRectApplyAffineTransform
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.timeIntervalSinceNow
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSDate
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

private var counter = 0

private var swept = false
private val TEMP_PREFIXES = listOf("m_", "rec_", "thumb_", "musicrant_save_")

private fun newTempPath(extension: String): String {
    sweepOnce()
    return NSTemporaryDirectory() + "m_${Random.nextLong().toULong()}_${counter++}.$extension"
}

internal fun tempPathFor(extension: String): String = newTempPath(extension)

/**
 * Clips and previews written here are only needed while a post or message goes up. Nothing
 * else removes them (iOS empties tmp only when it's short of space), so clear out
 * yesterday's once per launch.
 */
@OptIn(ExperimentalForeignApi::class)
private fun sweepOnce() {
    if (swept) return
    swept = true
    val fm = NSFileManager.defaultManager
    val dir = NSTemporaryDirectory()
    val names = fm.contentsOfDirectoryAtPath(dir, null) ?: return
    for (name in names) {
        // Ours only: upload copies, camera recordings, thumbnail and save-to-photos copies.
        if (name !is String || TEMP_PREFIXES.none { name.startsWith(it) }) continue
        val path = dir + name
        val modified = fm.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate ?: continue
        if (modified.timeIntervalSinceNow < -24 * 60 * 60.0) fm.removeItemAtPath(path, null)
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeTempFile(bytes: ByteArray, extension: String): String {
    val path = newTempPath(extension)
    val data = if (bytes.isEmpty()) NSData() else bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    data.writeToFile(path, true)
    return path
}

@OptIn(ExperimentalForeignApi::class)
actual fun readFileBytes(path: String): ByteArray? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val size = data.length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    return out
}

@OptIn(ExperimentalForeignApi::class)
actual fun deleteFile(path: String) {
    NSFileManager.defaultManager.removeItemAtPath(path, null)
}

@OptIn(ExperimentalForeignApi::class)
private fun videoTrack(asset: AVAsset): AVAssetTrack? =
    asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack

/** The track's displayed size: naturalSize run through its rotation. */
@OptIn(ExperimentalForeignApi::class)
private fun displaySize(track: AVAssetTrack): Pair<Double, Double> {
    val (w, h) = track.naturalSize.useContents { width to height }
    return CGRectApplyAffineTransform(CGRectMake(0.0, 0.0, w, h), track.preferredTransform)
        .useContents { abs(size.width) to abs(size.height) }
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun videoInfo(path: String): VideoInfo? = withContext(Dispatchers.Default) {
    val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    val track = videoTrack(asset) ?: return@withContext null
    val (w, h) = displaySize(track)
    val seconds = CMTimeGetSeconds(asset.duration)
    VideoInfo(w.roundToInt(), h.roundToInt(), if (seconds.isNaN()) 0L else (seconds * 1000).toLong())
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun videoFrameJpeg(path: String, atMs: Long, maxSide: Int): ByteArray? = withContext(Dispatchers.Default) {
    val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    val generator = AVAssetImageGenerator(asset).apply {
        appliesPreferredTrackTransform = true
        maximumSize = CGSizeMake(maxSide.toDouble(), maxSide.toDouble())
    }
    val cg = generator.copyCGImageAtTime(CMTimeMakeWithSeconds(atMs / 1000.0, 600), null, null)
        ?: return@withContext null
    val jpeg = UIImageJPEGRepresentation(UIImage.imageWithCGImage(cg), 0.8) ?: return@withContext null
    val size = jpeg.length.toInt()
    ByteArray(size).also { out -> if (size > 0) out.usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) } }
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun exportVideo(
    path: String, startMs: Long, endMs: Long, crop: CropRect?, maxSide: Int, bitrate: Int?,
): String? {
    val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    val source = videoTrack(asset) ?: return null
    val composition = AVMutableComposition()
    val range = CMTimeRangeMake(
        CMTimeMakeWithSeconds(startMs / 1000.0, 600),
        CMTimeMakeWithSeconds((endMs - startMs).coerceAtLeast(1) / 1000.0, 600),
    )
    val videoOut = composition.addMutableTrackWithMediaType(AVMediaTypeVideo, 0) ?: return null
    if (!videoOut.insertTimeRange(range, ofTrack = source, atTime = kCMTimeZero.readValue(), error = null)) return null
    (asset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack)?.let { audio ->
        composition.addMutableTrackWithMediaType(AVMediaTypeAudio, 0)
            ?.insertTimeRange(range, ofTrack = audio, atTime = kCMTimeZero.readValue(), error = null)
    }

    // Upright first: the rotation moves the frame's origin, so shift it back to (0, 0)...
    val (natW, natH) = source.naturalSize.useContents { width to height }
    val pref = source.preferredTransform
    val (ox, oy) = CGRectApplyAffineTransform(CGRectMake(0.0, 0.0, natW, natH), pref)
        .useContents { origin.x to origin.y }
    val (dispW, dispH) = displaySize(source)
    var transform: CValue<CGAffineTransform> = CGAffineTransformConcat(pref, CGAffineTransformMakeTranslation(-ox, -oy))
    // ...then move the crop's corner to the origin, then scale down if it's still huge.
    val cx = crop?.left?.toDouble() ?: 0.0
    val cy = crop?.top?.toDouble() ?: 0.0
    val cw = crop?.width?.toDouble() ?: dispW
    val ch = crop?.height?.toDouble() ?: dispH
    transform = CGAffineTransformConcat(transform, CGAffineTransformMakeTranslation(-cx, -cy))
    val scale = minOf(1.0, maxSide / max(cw, ch))
    transform = CGAffineTransformConcat(transform, CGAffineTransformMakeScale(scale, scale))
    // Even dimensions: H.264 won't encode odd ones.
    val outW = ((cw * scale).roundToInt() / 2 * 2).coerceAtLeast(2)
    val outH = ((ch * scale).roundToInt() / 2 * 2).coerceAtLeast(2)

    val layer = AVMutableVideoCompositionLayerInstruction.videoCompositionLayerInstructionWithAssetTrack(videoOut)
    layer.setTransform(transform, atTime = kCMTimeZero.readValue())
    val instruction = AVMutableVideoCompositionInstruction().apply {
        setTimeRange(CMTimeRangeMake(kCMTimeZero.readValue(), composition.duration))
        setLayerInstructions(listOf(layer))
    }
    val video = AVMutableVideoComposition().apply {
        setRenderSize(CGSizeMake(outW.toDouble(), outH.toDouble()))
        setFrameDuration(CMTimeMake(1, 30))
        setInstructions(listOf(instruction))
    }

    val outPath = newTempPath("mp4")
    val session = AVAssetExportSession(asset = composition, presetName = AVAssetExportPresetHighestQuality)
    session.outputURL = NSURL.fileURLWithPath(outPath)
    session.outputFileType = AVFileTypeMPEG4
    session.videoComposition = video
    session.shouldOptimizeForNetworkUse = true
    return suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { session.cancelExport() }
        session.exportAsynchronouslyWithCompletionHandler {
            val ok = session.status == AVAssetExportSessionStatusCompleted
            if (!ok) deleteFile(outPath)
            if (cont.isActive) cont.resume(if (ok) outPath else null)
        }
    }
}
