package app.musicrant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import app.musicrant.core.links.DeepLinks
import app.musicrant.core.platform.ActivityProvider
import app.musicrant.core.push.PushNavigation
import app.musicrant.core.push.pushController
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* token upload is independent of this */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ensureNotificationPermission()
        fetchPushToken()
        handlePushIntent(intent)
        handleLinkIntent(intent)

        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePushIntent(intent)
        handleLinkIntent(intent)
    }

    /** A shared musicrant.app link (or musicrant:// from the website) opened the app. */
    private fun handleLinkIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        intent.dataString?.let(DeepLinks::handle)
    }

    /** A tapped FCM notification launches us with its data payload as intent extras. */
    private fun handlePushIntent(intent: Intent?) {
        val extras = intent?.extras ?: return
        val type = extras.getString("type") ?: return
        val data = buildMap {
            put("type", type)
            extras.getString("conversation_id")?.let { put("conversation_id", it) }
            extras.getString("target_review_id")?.let { put("target_review_id", it) }
        }
        PushNavigation.handle(data)
    }

    /** Android 13+ needs runtime consent before notifications can be shown. */
    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** The current token (onNewToken only fires on rotation, so pull it once on launch). */
    private fun fetchPushToken() {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            pushController().onToken(token)
        }
    }

    override fun onResume() {
        super.onResume()
        ActivityProvider.current = this
    }

    override fun onPause() {
        super.onPause()
        if (ActivityProvider.current === this) ActivityProvider.current = null
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
