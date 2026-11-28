package app.musicrant.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.musicrant.core.network.ExternalHttpClient
import app.musicrant.ui.theme.LocalIsTopScreen
import coil3.compose.AsyncImage
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.koin.compose.koinInject

private class GifFrames(val frames: List<ImageBitmap>, val durationsMs: List<Long>, val bytes: Long)

// Decoded frames are big (w*h*4 per frame). The cache is bounded by what it holds in bytes,
// not by how many gifs: twelve entries of up to 48MB each could pin over half a gigabyte for
// the life of the process, which is what the old limits allowed. A gif whose frames alone
// would pass MAX_DECODED_BYTES plays as a still instead.
private const val CACHE_BYTES = 48L * 1024 * 1024
private const val CACHE_ENTRIES = 64          // mostly "this one is a still" markers
private const val MAX_DECODED_BYTES = 16L * 1024 * 1024
private const val MIN_FRAME_MS = 20L
// A grid of gifs appearing at once (the picker) would otherwise decode them all together.
private val decodeGate = kotlinx.coroutines.sync.Semaphore(2)

private object GifCache {
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, GifFrames?>()

    suspend fun get(url: String, http: ExternalHttpClient): GifFrames? {
        mutex.withLock { if (entries.containsKey(url)) return entries[url].also { touch(url) } }
        val decoded = runCatching {
            val bytes = http.client.get(url).readRawBytes()
            decodeGate.acquire()
            try {
                withContext(Dispatchers.Default) { decode(bytes) }
            } finally {
                decodeGate.release()
            }
        }.getOrNull()
        mutex.withLock {
            entries[url] = decoded
            // Oldest first, never the one just added. Frames still on screen stay alive
            // through the composable holding them; this only stops the cache pinning them.
            var held = entries.values.sumOf { it?.bytes ?: 0L }
            while ((held > CACHE_BYTES || entries.size > CACHE_ENTRIES) && entries.size > 1) {
                val oldest = entries.keys.first()
                if (oldest == url) break
                held -= entries.remove(oldest)?.bytes ?: 0L
            }
        }
        return decoded
    }

    private fun touch(url: String) {
        val v = entries.remove(url)
        entries[url] = v
    }

    private fun decode(bytes: ByteArray): GifFrames? {
        val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
        val count = codec.frameCount
        if (count <= 1) return null
        val info = codec.imageInfo
        if (info.width.toLong() * info.height * 4 * count > MAX_DECODED_BYTES) return null
        val infos = codec.framesInfo
        val frames = ArrayList<ImageBitmap>(count)
        var prev: Bitmap? = null
        for (i in 0 until count) {
            val bmp = Bitmap().apply { allocPixels(info) }
            val p = prev
            // Most frames only paint what changed since the previous one; decoding on top of it
            // keeps this linear instead of re-decoding the whole chain for every frame.
            val incremental = p != null && infos[i].requiredFrame != -1 && runCatching {
                Canvas(bmp).drawImage(Image.makeFromBitmap(p), 0f, 0f)
                codec.readPixels(bmp, i, i - 1)
            }.isSuccess
            if (!incremental) codec.readPixels(bmp, i)
            bmp.setImmutable()
            frames += bmp.asComposeImageBitmap()
            prev = bmp
        }
        val durations = infos.map { maxOf(it.duration.toLong(), MIN_FRAME_MS) }
        return GifFrames(frames, durations, info.width.toLong() * info.height * 4 * count)
    }
}

@Composable
actual fun GifImage(url: String, contentDescription: String?, modifier: Modifier, contentScale: ContentScale) {
    val http: ExternalHttpClient = koinInject()
    val gif by produceState<GifFrames?>(null, url) { value = GifCache.get(url, http) }
    val g = gif
    if (g == null) {
        // Still loading, or a still: Coil draws the first frame meanwhile.
        AsyncImage(model = url, contentDescription = contentDescription, contentScale = contentScale, modifier = modifier)
        return
    }
    var index by remember(g) { mutableIntStateOf(0) }
    // A screen that is covered by another one stays composed; its gifs don't need to run.
    val visible = LocalIsTopScreen.current
    LaunchedEffect(g, visible) {
        while (visible) {
            delay(g.durationsMs[index])
            index = (index + 1) % g.frames.size
        }
    }
    Image(bitmap = g.frames[index], contentDescription = contentDescription, contentScale = contentScale, modifier = modifier)
}
