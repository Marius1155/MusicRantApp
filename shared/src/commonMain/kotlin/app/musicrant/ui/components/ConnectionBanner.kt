package app.musicrant.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.core.offline.Connectivity
import kotlinx.coroutines.delay

// A blip shorter than this (a lift, a Wi-Fi handover) never shows the strip.
private const val SHOW_AFTER_MS = 1_500L
private const val BACK_ONLINE_MS = 2_000L

/**
 * A slim strip above the tab bar while the app can't reach the server (D18): a muted dot and
 * one line saying what you're looking at. When the connection returns it says so for two
 * seconds, then folds away. Flat, no colour alarm: being offline isn't an error.
 */
@Composable
fun ConnectionBanner(modifier: Modifier = Modifier) {
    val offline by Connectivity.offline.collectAsStateWithLifecycle()
    var showOffline by remember { mutableStateOf(false) }
    var showBack by remember { mutableStateOf(false) }

    LaunchedEffect(offline) {
        if (offline) {
            showBack = false
            delay(SHOW_AFTER_MS)
            showOffline = true
        } else if (showOffline) {
            showOffline = false
            showBack = true
            delay(BACK_ONLINE_MS)
            showBack = false
        }
    }

    AnimatedVisibility(
        visible = showOffline || showBack,
        enter = expandVertically(expandFrom = Alignment.Bottom),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = modifier,
    ) {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant.copy(alpha = 0.6f)))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape)
                        .background(if (showBack) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.7f)),
                )
                Text(
                    if (showBack) "Back online" else "You're offline",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                if (!showBack) {
                    Text(
                        "Showing saved posts and messages",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
