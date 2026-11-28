package app.musicrant.core.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import app.musicrant.core.platform.ActivityProvider
import java.io.File

actual fun startNetworkMonitor(onChange: (Boolean) -> Unit) {
    val context = ActivityProvider.appContext ?: return
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    fun usable(caps: NetworkCapabilities?) =
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    onChange(usable(cm.getNetworkCapabilities(cm.activeNetwork)))
    cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = onChange(usable(caps))
        override fun onLost(network: Network) = onChange(false)
    })
}

actual fun offlineCacheDir(): String {
    val base = ActivityProvider.appContext?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
    return File(base, "offline").apply { mkdirs() }.absolutePath
}

actual fun writeTextAtomically(path: String, text: String) {
    runCatching {
        val target = File(path)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }
}

actual fun readText(path: String): String? = runCatching { File(path).takeIf { it.exists() }?.readText() }.getOrNull()

actual fun deleteFile(path: String) { runCatching { File(path).delete() } }

actual fun deleteDirectory(path: String) { runCatching { File(path).deleteRecursively() } }
