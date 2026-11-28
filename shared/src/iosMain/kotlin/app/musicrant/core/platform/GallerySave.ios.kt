package app.musicrant.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAssetResourceTypeVideo
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume

@OptIn(ExperimentalForeignApi::class)
actual suspend fun saveToGallery(bytes: ByteArray, isVideo: Boolean, isGif: Boolean): Boolean {
    // Add-only access: we can put things in Photos without being able to read the library.
    val allowed = suspendCancellableCoroutine { cont ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
            cont.resume(status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited)
        }
    }
    if (!allowed || bytes.isEmpty()) return false
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    // Photos imports video from a file, not from memory.
    val videoUrl = if (isVideo) {
        NSURL.fileURLWithPath(NSTemporaryDirectory() + "musicrant_save_${bytes.size}.mp4").also { data.writeToURL(it, atomically = true) }
    } else null
    return suspendCancellableCoroutine { cont ->
        PHPhotoLibrary.sharedPhotoLibrary().performChanges({
            val request = PHAssetCreationRequest.creationRequestForAsset()
            if (videoUrl != null) request.addResourceWithType(PHAssetResourceTypeVideo, fileURL = videoUrl, options = null)
            else request.addResourceWithType(PHAssetResourceTypePhoto, data = data, options = null)
        }) { success, _ ->
            videoUrl?.let { NSFileManager.defaultManager.removeItemAtURL(it, null) }
            cont.resume(success)
        }
    }
}
