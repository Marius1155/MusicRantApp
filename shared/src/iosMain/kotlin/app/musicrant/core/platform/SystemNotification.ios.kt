package app.musicrant.core.platform

import platform.Foundation.NSUUID
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

actual fun showSystemNotification(title: String, body: String) {
    val content = UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(body)
        setSound(UNNotificationSound.defaultSound)
    }
    // No trigger = deliver now.
    val request = UNNotificationRequest.requestWithIdentifier(NSUUID().UUIDString, content, null)
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request, null)
}

actual fun beginBackgroundWork(onExpired: () -> Unit): () -> Unit {
    val app = UIApplication.sharedApplication
    var id = UIBackgroundTaskInvalid
    val end = {
        if (id != UIBackgroundTaskInvalid) {
            app.endBackgroundTask(id)
            id = UIBackgroundTaskInvalid
        }
    }
    // Out of background time: iOS is about to suspend the app mid-upload. Tell the user
    // (a local notification still goes out) before giving the time back.
    id = app.beginBackgroundTaskWithName("upload", expirationHandler = {
        if (id != UIBackgroundTaskInvalid) onExpired()
        end()
    })
    return end
}
