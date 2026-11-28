package app.musicrant.core.platform

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual suspend fun saveToGallery(bytes: ByteArray, isVideo: Boolean, isGif: Boolean): Boolean = withContext(Dispatchers.IO) {
    val context = ActivityProvider.current ?: return@withContext false
    val (mime, ext) = when {
        isVideo -> "video/mp4" to "mp4"
        isGif -> "image/gif" to "gif"
        else -> "image/jpeg" to "jpg"
    }
    val name = "MusicRANT_${System.currentTimeMillis()}.$ext"
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+: MediaStore, no permission needed for our own new files.
            val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/MusicRANT")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            // Older Android: the public folder (needs WRITE_EXTERNAL_STORAGE, declared up to API 28).
            val dir = File(Environment.getExternalStoragePublicDirectory(
                if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), "MusicRANT").apply { mkdirs() }
            val file = File(dir, name).apply { writeBytes(bytes) }
            android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
            true
        }
    }.getOrDefault(false)
}
