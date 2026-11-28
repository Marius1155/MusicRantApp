package app.musicrant.core.platform

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Effect
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

private var swept = false

private fun tempDir(): File =
    (ActivityProvider.current?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp"))
        .resolve("media").apply {
            mkdirs()
            // Clips and previews written here are only needed while a post or message goes
            // up. Nothing else removes them, so clear out yesterday's once per launch.
            if (!swept) {
                swept = true
                val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                runCatching { listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() } }
            }
        }

actual fun newTempFilePath(extension: String): String =
    File(tempDir(), "m_${System.nanoTime()}.$extension").absolutePath

actual fun writeTempFile(bytes: ByteArray, extension: String): String {
    val f = File(tempDir(), "m_${System.nanoTime()}.$extension")
    f.writeBytes(bytes)
    return f.absolutePath
}

actual fun readFileBytes(path: String): ByteArray? = runCatching { File(path).readBytes() }.getOrNull()

actual fun deleteFile(path: String) { runCatching { File(path).delete() } }

actual suspend fun videoInfo(path: String): VideoInfo? = withContext(Dispatchers.IO) {
    runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(path)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (rot % 180 != 0) VideoInfo(h, w, d) else VideoInfo(w, h, d)
        }
    }.getOrNull()
}

actual suspend fun videoFrameJpeg(path: String, atMs: Long, maxSide: Int): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(path)
            // Frames come back upright (the retriever applies the rotation).
            val frame = r.getFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@use null
            val scale = maxSide.toFloat() / max(frame.width, frame.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(frame, (frame.width * scale).roundToInt().coerceAtLeast(1),
                                          (frame.height * scale).roundToInt().coerceAtLeast(1), true)
            } else frame
            ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        }
    }.getOrNull()
}

actual suspend fun exportVideo(
    path: String, startMs: Long, endMs: Long, crop: CropRect?, maxSide: Int, bitrate: Int?,
): String? {
    val context = ActivityProvider.current?.applicationContext ?: return null
    val info = videoInfo(path) ?: return null
    val out = File(tempDir(), "edit_${System.nanoTime()}.mp4")
    val item = MediaItem.Builder()
        .setUri(Uri.fromFile(File(path)))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
        )
        .build()
    val videoEffects = mutableListOf<Effect>()
    var outW = info.width
    var outH = info.height
    if (crop != null && info.width > 0 && info.height > 0) {
        // Media3 applies the clip's rotation before effects, so these are displayed-frame
        // coordinates, in NDC (-1..1, y up).
        val l = crop.left.toFloat() / info.width * 2 - 1
        val r = (crop.left + crop.width).toFloat() / info.width * 2 - 1
        val t = 1 - crop.top.toFloat() / info.height * 2
        val b = 1 - (crop.top + crop.height).toFloat() / info.height * 2
        videoEffects += Crop(l, r, b, t)
        outW = crop.width
        outH = crop.height
    }
    val longest = max(outW, outH)
    if (longest > maxSide) {
        val s = maxSide.toFloat() / longest
        // Even dimensions: H.264 encoders reject odd ones.
        videoEffects += Presentation.createForWidthAndHeight(
            ((outW * s).roundToInt() / 2) * 2, ((outH * s).roundToInt() / 2) * 2, Presentation.LAYOUT_SCALE_TO_FIT,
        )
    }
    val edited = EditedMediaItem.Builder(item).setEffects(Effects(emptyList(), videoEffects)).build()

    // Transformer must be driven from a Looper thread; its callbacks come back on it too.
    return withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val builder = Transformer.Builder(context)
            if (bitrate != null) {
                builder.setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                        .build(),
                )
            }
            val transformer = builder
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(out.absolutePath)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        out.delete()
                        if (cont.isActive) cont.resume(null)
                    }
                })
                .build()
            cont.invokeOnCancellation { runCatching { transformer.cancel() }; out.delete() }
            transformer.start(edited, out.absolutePath)
        }
    }
}
