package app.musicrant.push

import android.Manifest
import app.musicrant.core.push.InAppNotifications
import app.musicrant.core.platform.ActivityProvider
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.musicrant.R
import app.musicrant.core.push.pushController
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives FCM callbacks: token rotations (forwarded to the shared PushController for upload)
 * and messages that arrive while the app is foregrounded (shown as a local notification; the
 * system tray handles them automatically when backgrounded).
 */
class MusicRantMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        pushController().onToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        // App open: show it as the app's own in-app banner instead of a system notification.
        if (ActivityProvider.current != null) {
            InAppNotifications.fromPush(notification.title.orEmpty(), notification.body.orEmpty(), message.data)
            return
        }
        showNotification(
            title = notification.title ?: getString(R.string.app_name),
            body = notification.body.orEmpty(),
        )
    }

    @SuppressLint("MissingPermission") // guarded by the permission check below
    private fun showNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val builder = NotificationCompat.Builder(this, getString(R.string.default_notification_channel_id))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        NotificationManagerCompat.from(this).notify(System.currentTimeMillis().toInt(), builder.build())
    }
}
