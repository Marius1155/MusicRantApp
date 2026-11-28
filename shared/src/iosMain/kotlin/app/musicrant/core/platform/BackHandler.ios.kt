package app.musicrant.core.platform

import androidx.compose.runtime.Composable

// iOS back is the SwipeBackHost edge-swipe gesture; there's no system back button to hook.
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
}
