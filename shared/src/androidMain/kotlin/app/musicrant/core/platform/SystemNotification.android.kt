package app.musicrant.core.platform

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.koin.mp.KoinPlatform

// Same channel the push service uses (created in MusicRantApplication).
private const val CHANNEL_ID = "musicrant_default"

actual fun showSystemNotification(title: String, body: String) {
    val context = runCatching { KoinPlatform.getKoin().get<Context>() }.getOrNull() ?: return
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    // Tapping it opens the app.
    val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
    val icon = context.applicationInfo.icon
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(icon)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .apply { open?.let { setContentIntent(it) } }
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), notification) }
}

actual fun beginBackgroundWork(onExpired: () -> Unit): () -> Unit = {}
