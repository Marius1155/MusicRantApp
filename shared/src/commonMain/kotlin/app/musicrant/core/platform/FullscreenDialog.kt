package app.musicrant.core.platform

import androidx.compose.runtime.Composable

/**
 * A full-window dialog with no scrim of its own, so the viewer can fade its black backdrop and
 * let the screen underneath show through while it's being dragged away.
 */
@Composable
expect fun FullscreenDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit)
