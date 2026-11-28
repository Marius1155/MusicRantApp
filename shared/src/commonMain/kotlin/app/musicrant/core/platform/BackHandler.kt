package app.musicrant.core.platform

import androidx.compose.runtime.Composable

/**
 * Routes the platform back action to the in-app back stack. On Android this is the system
 * back button / predictive-back gesture; on iOS back is the SwipeBackHost edge gesture, so the
 * actual is a no-op there.
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
