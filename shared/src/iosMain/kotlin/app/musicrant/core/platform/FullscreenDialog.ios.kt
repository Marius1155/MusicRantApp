package app.musicrant.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun FullscreenDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismissRequest,
        // Closed only by its own controls: a stray "outside" event (the keyboard going away as
        // focus leaves a text field) was closing the cropper the moment it opened.
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            // Lay out under the status bar and home indicator too, so a viewer's black
            // backdrop reaches the very top and bottom instead of stopping at the safe area.
            // Controls inside still pad themselves with statusBars/navigationBars insets.
            usePlatformInsets = false,
            scrimColor = Color.Transparent,
        ),
        content = content,
    )
}
