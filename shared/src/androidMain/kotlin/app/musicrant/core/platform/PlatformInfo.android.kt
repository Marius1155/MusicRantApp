package app.musicrant.core.platform

import android.os.Build

private class AndroidPlatformInfo : PlatformInfo {
    override val os: String = "android"
    override val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    override val appVersion: String
        get() = ActivityProvider.current?.let { a ->
            runCatching {
                val info = a.packageManager.getPackageInfo(a.packageName, 0)
                @Suppress("DEPRECATION") "${info.versionName} (${info.versionCode})"
            }.getOrNull()
        } ?: ""
}

actual fun platformInfo(): PlatformInfo = AndroidPlatformInfo()
