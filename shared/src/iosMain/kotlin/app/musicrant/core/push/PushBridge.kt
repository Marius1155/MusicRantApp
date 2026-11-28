package app.musicrant.core.push

import org.koin.mp.KoinPlatform

/** Entry point Swift calls (from the AppDelegate) whenever APNs/FCM delivers a token. */
@Suppress("unused") // called from Swift
fun onPushTokenReceived(token: String) {
    KoinPlatform.getKoin().get<PushController>().onToken(token)
}
