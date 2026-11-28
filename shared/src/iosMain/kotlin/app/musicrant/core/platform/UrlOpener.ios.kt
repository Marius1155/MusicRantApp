package app.musicrant.core.platform

import platform.Foundation.NSURL
import platform.UIKit.UIApplication

/**
 * `openURL:` has been a no-op since iOS 10 deprecated it — taps on links looked dead. The
 * options/completionHandler variant is the one that still actually opens anything.
 */
actual fun openUrl(url: String) {
    // Web links only: these URLs come from other people (message links, catalog data), and
    // any other scheme would let them open another app or start a call.
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
    val nsUrl = NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
}
