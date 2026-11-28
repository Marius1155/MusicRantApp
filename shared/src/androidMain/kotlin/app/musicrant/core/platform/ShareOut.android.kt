package app.musicrant.core.platform

import android.content.Intent

actual fun shareExternally(text: String) {
    val activity = ActivityProvider.current ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { activity.startActivity(Intent.createChooser(send, null)) }
}
