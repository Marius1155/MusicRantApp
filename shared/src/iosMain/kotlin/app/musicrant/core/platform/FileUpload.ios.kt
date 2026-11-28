package app.musicrant.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.uploadTaskWithRequest
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun newTempFilePath(extension: String): String = tempPathFor(extension)

@OptIn(ExperimentalForeignApi::class)
actual fun fileSize(path: String): Long =
    (NSFileManager.defaultManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)
        ?.longLongValue ?: -1L

/**
 * NSURLSession's upload-from-file streams the file and sets Content-Length from it, which a
 * presigned S3 PUT needs. The Ktor request path would want the body in memory.
 */
@OptIn(ExperimentalForeignApi::class)
actual suspend fun putFile(url: String, headers: Map<String, String>, contentType: String, path: String) {
    val request = NSMutableURLRequest(uRL = NSURL(string = url))
    request.setHTTPMethod("PUT")
    headers.forEach { (name, value) ->
        if (!name.equals("Content-Type", ignoreCase = true)) request.setValue(value, forHTTPHeaderField = name)
    }
    request.setValue(contentType, forHTTPHeaderField = "Content-Type")
    suspendCancellableCoroutine<Unit> { cont ->
        val task = NSURLSession.sharedSession.uploadTaskWithRequest(
            request = request,
            fromFile = NSURL.fileURLWithPath(path),
            completionHandler = { data: NSData?, response: NSURLResponse?, error: NSError? ->
                val status = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
                when {
                    error != null ->
                        cont.resumeWithException(IllegalStateException("Upload failed: ${error.localizedDescription}"))
                    status !in 200..299 -> {
                        val body = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString() }.orEmpty()
                        cont.resumeWithException(IllegalStateException("Upload failed ($status): ${body.take(300)}"))
                    }
                    else -> cont.resume(Unit)
                }
            },
        )
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}
