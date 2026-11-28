package app.musicrant.core.platform

import platform.Foundation.NSBundle
import platform.UIKit.UIDevice

private class IosPlatformInfo : PlatformInfo {
    override val os: String = "ios"
    override val deviceName: String = UIDevice.currentDevice.name
    override val appVersion: String
        get() {
            val info = NSBundle.mainBundle.infoDictionary
            val version = info?.get("CFBundleShortVersionString") as? String ?: return ""
            val build = info["CFBundleVersion"] as? String
            return if (build != null) "$version ($build)" else version
        }
}

actual fun platformInfo(): PlatformInfo = IosPlatformInfo()
