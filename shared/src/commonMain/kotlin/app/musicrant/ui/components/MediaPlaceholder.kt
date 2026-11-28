package app.musicrant.ui.components

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * The gray a photo, video or GIF sits on until it has loaded. Applied after the media's own
 * size and clip, so the placeholder has exactly its size, aspect ratio and corner radius.
 */
@Composable
fun mediaPlaceholderColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

@Composable
fun Modifier.mediaPlaceholder(): Modifier = background(mediaPlaceholderColor())
