package app.musicrant.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerMediaType
import platform.UIKit.UIImagePickerControllerMediaURL
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.coroutines.resume

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    val out = ByteArray(size)
    out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

// UIImagePickerController.delegate is weak; keep our delegate alive until it fires.
private val retainedDelegates = mutableListOf<NSObject>()

actual suspend fun pickMedia(video: Boolean): PickedMedia? =
    pick(if (video) listOf("public.movie") else listOf("public.image"))

actual suspend fun pickGalleryMedia(): PickedMedia? = pick(listOf("public.image", "public.movie"))

actual fun cameraAvailable(): Boolean =
    UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)

actual suspend fun takePhoto(): PickedMedia? =
    if (!cameraAvailable()) null
    else pick(listOf("public.image"), UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)

actual suspend fun recordVideo(): PickedMedia? =
    if (!cameraAvailable()) null
    else pick(listOf("public.movie"), UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera, maxVideoSeconds = 60.0)

@OptIn(ExperimentalForeignApi::class)
private suspend fun pick(
    mediaTypes: List<String>,
    source: UIImagePickerControllerSourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary,
    maxVideoSeconds: Double? = null,
): PickedMedia? = suspendCancellableCoroutine { cont ->
    val picker = UIImagePickerController()
    picker.sourceType = source
    picker.mediaTypes = mediaTypes
    maxVideoSeconds?.let { picker.videoMaximumDuration = it }

    val delegate = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
        override fun imagePickerController(
            picker: UIImagePickerController,
            didFinishPickingMediaWithInfo: Map<Any?, *>,
        ) {
            retainedDelegates.remove(this)
            val isVideo = (didFinishPickingMediaWithInfo[UIImagePickerControllerMediaType] as? String) == "public.movie"
            val media: PickedMedia? = if (isVideo) {
                // The picker's file is temporary and goes when the picker does: copy it into
                // our temp folder, file to file. Reading it into memory is what crashed on long
                // clips (D17).
                (didFinishPickingMediaWithInfo[UIImagePickerControllerMediaURL] as? NSURL)
                    ?.path
                    ?.let { from ->
                        val to = tempPathFor("mov")
                        if (NSFileManager.defaultManager.copyItemAtPath(from, toPath = to, error = null)) to else null
                    }
                    ?.let { PickedMedia.videoFile(it, "upload.mov") }
            } else {
                (didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)
                    ?.let { UIImageJPEGRepresentation(it, 0.9) }
                    ?.let { PickedMedia(it.toByteArray(), "upload.jpg", isVideo = false) }
            }
            // Hand the result back only once the picker is fully gone: whatever the app shows
            // next (the cropper is a dialog) was torn down again when it appeared mid-dismissal.
            picker.dismissViewControllerAnimated(true) { cont.resume(media) }
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
            retainedDelegates.remove(this)
            picker.dismissViewControllerAnimated(true) { cont.resume(null) }
        }
    }
    retainedDelegates.add(delegate)
    picker.delegate = delegate

    val root = UIApplication.sharedApplication.keyWindow?.rootViewController
    if (root == null) {
        retainedDelegates.remove(delegate)
        cont.resume(null)
    } else {
        root.presentViewController(picker, animated = true, completion = null)
    }
}
