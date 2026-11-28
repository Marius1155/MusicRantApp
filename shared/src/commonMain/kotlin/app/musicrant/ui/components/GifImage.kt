package app.musicrant.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

/**
 * An animated GIF. Android's Coil decodes animation natively; Coil has no animated decoder on
 * iOS (its gif module is Android-only), so iOS plays the frames itself.
 */
@Composable
expect fun GifImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
)
