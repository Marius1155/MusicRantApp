package app.musicrant.core.push

import app.musicrant.core.AppState
import app.musicrant.core.platform.showSystemNotification

/**
 * Tells the user something they posted didn't go up, whatever the reason (a photo that failed
 * the content check, a video that couldn't be processed, no connection...): the in-app banner
 * while the app is open, a notification on the phone when it isn't.
 * [kind] is "post", "reply" or "review".
 */
fun notifyPostFailed(kind: String, reason: String) {
    val title = when (kind) {
        "reply" -> "Your reply couldn't be posted"
        "review" -> "Your review couldn't be posted"
        "edit" -> "Your edit couldn't be saved"
        else -> "Your post couldn't be shared"
    }
    if (AppState.inForeground) {
        InAppNotifications.show(
            InAppBanner(title, reason, null, BannerTarget.Activity, key = "postfail:$title:$reason:${kotlin.random.Random.nextInt()}"),
        )
    } else {
        showSystemNotification(title, reason)
    }
}
