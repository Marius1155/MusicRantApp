package app.musicrant.core.platform

import android.content.Intent
import android.net.Uri

actual fun openUrl(url: String) {
    // Web links only: these URLs come from other people (message links, catalog data), and
    // any other scheme would let them open another app or start a call.
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
    val activity = ActivityProvider.current ?: return
    runCatching {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
