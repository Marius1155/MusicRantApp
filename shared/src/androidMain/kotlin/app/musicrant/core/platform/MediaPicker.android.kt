package app.musicrant.core.platform

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.activity.result.contract.ActivityResultContracts.CaptureVideo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.resume

/** Image-only picks (profile/banner/cover crop flows) go through the modern photo picker. */
actual suspend fun pickMedia(video: Boolean): PickedMedia? {
    val activity = ActivityProvider.current as? ComponentActivity ?: return null
    val type = if (video) PickVisualMedia.VideoOnly else PickVisualMedia.ImageOnly
    val uri: Uri = suspendCancellableCoroutine { cont ->
        val key = "pick_media_${UUID.randomUUID()}"
        var launcher: ActivityResultLauncher<PickVisualMediaRequest>? = null
        launcher = activity.activityResultRegistry.register(key, PickVisualMedia()) { result ->
            launcher?.unregister()
            cont.resume(result)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        launcher.launch(PickVisualMediaRequest(type))
    } ?: return null
    return read(activity, uri)
}

/**
 * Chat attachments open the device gallery (ACTION_PICK) rather than the photo-picker, which on
 * some devices falls back to the document/file browser. Shows both photos and videos.
 */
actual suspend fun pickGalleryMedia(): PickedMedia? {
    val activity = ActivityProvider.current as? ComponentActivity ?: return null
    val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
    }
    val uri: Uri = suspendCancellableCoroutine { cont ->
        val key = "pick_gallery_${UUID.randomUUID()}"
        var launcher: ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register(key, StartActivityForResult()) { result ->
            launcher?.unregister()
            cont.resume(result.data?.data)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        launcher.launch(intent)
    } ?: return null
    return read(activity, uri)
}

private suspend fun read(activity: ComponentActivity, uri: Uri): PickedMedia? =
    withContext(Dispatchers.IO) {
        val isVideo = activity.contentResolver.getType(uri)?.startsWith("video") == true
        val name = "upload_${System.currentTimeMillis()}" + if (isVideo) ".mp4" else ".jpg"
        if (isVideo) {
            // Streamed into our temp folder, never read whole: readBytes() on a long clip
            // overran the app's heap (D17).
            val path = newTempFilePath("mp4")
            val copied = activity.contentResolver.openInputStream(uri)?.use { input ->
                File(path).outputStream().use { input.copyTo(it, 64 * 1024) }
            }
            return@withContext if (copied != null && copied > 0) PickedMedia.videoFile(path, name)
            else { File(path).delete(); null }
        }
        val bytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext null
        PickedMedia(bytes, name, isVideo)
    }

actual fun cameraAvailable(): Boolean =
    ActivityProvider.current?.packageManager?.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) == true

/**
 * Full-resolution capture: the camera app writes into a file we own (shared through the app's
 * FileProvider), rather than the thumbnail-sized bitmap TakePicturePreview returns.
 */
actual suspend fun takePhoto(): PickedMedia? {
    val activity = ActivityProvider.current as? ComponentActivity ?: return null
    if (!cameraAvailable()) return null
    val dir = File(activity.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
    val saved: Boolean = suspendCancellableCoroutine { cont ->
        val key = "take_photo_${UUID.randomUUID()}"
        var launcher: ActivityResultLauncher<Uri>? = null
        launcher = activity.activityResultRegistry.register(key, TakePicture()) { ok ->
            launcher?.unregister()
            cont.resume(ok)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        launcher.launch(uri)
    }
    return withContext(Dispatchers.IO) {
        val bytes = if (saved && file.exists()) file.readBytes() else null
        file.delete()
        bytes?.takeIf { it.isNotEmpty() }?.let { PickedMedia(it, "camera_${System.currentTimeMillis()}.jpg") }
    }
}

/** Same approach as [takePhoto]: the camera app records into a file we own. */
actual suspend fun recordVideo(): PickedMedia? {
    val activity = ActivityProvider.current as? ComponentActivity ?: return null
    if (!cameraAvailable()) return null
    val dir = File(activity.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "video_${System.currentTimeMillis()}.mp4")
    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
    val saved: Boolean = suspendCancellableCoroutine { cont ->
        val key = "record_video_${UUID.randomUUID()}"
        var launcher: ActivityResultLauncher<Uri>? = null
        launcher = activity.activityResultRegistry.register(key, CaptureVideo()) { ok ->
            launcher?.unregister()
            cont.resume(ok)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        launcher.launch(uri)
    }
    return withContext(Dispatchers.IO) {
        if (!saved || !file.exists() || file.length() == 0L) {
            file.delete()
            return@withContext null
        }
        // Moved (same cache volume, no copy) into the swept temp folder, not read into memory.
        val dest = File(newTempFilePath("mp4"))
        val path = if (file.renameTo(dest)) dest.absolutePath else file.absolutePath
        PickedMedia.videoFile(path, "camera_${System.currentTimeMillis()}.mp4")
    }
}
