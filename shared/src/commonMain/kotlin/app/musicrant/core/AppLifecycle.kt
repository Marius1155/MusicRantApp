package app.musicrant.core

import app.musicrant.data.messaging.MessagingSocket
import org.koin.mp.KoinPlatform

/**
 * App foreground/background hooks the platforms wire to their lifecycle. Foreground keeps the
 * realtime socket open (live delivery); background closes it so the server's presence key
 * expires and it falls back to sending push notifications.
 */
fun onAppForeground() {
    AppState.inForeground = true
    KoinPlatform.getKoin().get<MessagingSocket>().ensureStarted()
}

fun onAppBackground() {
    AppState.inForeground = false
    KoinPlatform.getKoin().get<MessagingSocket>().stop()
}

/** Whether the app is on screen right now (set by the platform lifecycle hooks above). */
object AppState {
    var inForeground: Boolean = true
}
