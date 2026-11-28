package app.musicrant.core.offline

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_get_main_queue

// Kept for the app's lifetime; a collected monitor stops reporting.
private var monitor: Any? = null

actual fun startNetworkMonitor(onChange: (Boolean) -> Unit) {
    if (monitor != null) return
    val m = nw_path_monitor_create()
    nw_path_monitor_set_update_handler(m) { path -> onChange(nw_path_get_status(path) == nw_path_status_satisfied) }
    nw_path_monitor_set_queue(m, dispatch_get_main_queue())
    nw_path_monitor_start(m)
    monitor = m
}

@OptIn(ExperimentalForeignApi::class)
actual fun offlineCacheDir(): String {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String
        ?: return platform.Foundation.NSTemporaryDirectory() + "offline"
    val dir = "$caches/offline"
    NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    return dir
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeTextAtomically(path: String, text: String) {
    val parent = path.substringBeforeLast('/')
    NSFileManager.defaultManager.createDirectoryAtPath(parent, withIntermediateDirectories = true, attributes = null, error = null)
    // atomically = true: written to a temp file and renamed into place
    (NSString.create(string = text)).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
}

@OptIn(ExperimentalForeignApi::class)
actual fun readText(path: String): String? =
    NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)

@OptIn(ExperimentalForeignApi::class)
actual fun deleteFile(path: String) {
    NSFileManager.defaultManager.removeItemAtPath(path, error = null)
}

@OptIn(ExperimentalForeignApi::class)
actual fun deleteDirectory(path: String) {
    NSFileManager.defaultManager.removeItemAtPath(path, error = null)
}
