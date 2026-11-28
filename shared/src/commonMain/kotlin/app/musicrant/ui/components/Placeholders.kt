package app.musicrant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import app.musicrant.ui.theme.AppIcons
import coil3.compose.AsyncImage

/**
 * The one "no picture" look across the app: a gray in the picture's own shape and corner radius,
 * with the symbol for what's missing in it ([ObjectPlaceholder], [PersonPlaceholder]).
 */
@Composable
fun placeholderGray(): Color =
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f).compositeOver(MaterialTheme.colorScheme.background)

/**
 * A person with no profile picture: the same gray with a slightly different gray person in it,
 * like a contact photo — head a little above the middle, shoulders running off the bottom edge
 * (drawn, not an icon, so there's never a gap under them). [group] draws a group glyph instead
 * (a group chat without a photo).
 */
@Composable
fun PersonPlaceholder(modifier: Modifier = Modifier, group: Boolean = false) {
    val bg = placeholderGray()
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f).compositeOver(bg)
    if (group) {
        Box(modifier.background(bg), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Group, contentDescription = null, tint = ink, modifier = Modifier.fillMaxSize(0.62f))
        }
        return
    }
    Canvas(modifier.clipToBounds().background(bg)) {
        val w = size.width
        val h = size.height
        drawCircle(ink, radius = w * 0.19f, center = Offset(w / 2, h * 0.39f))
        drawOval(ink, topLeft = Offset(w * 0.12f, h * 0.65f), size = Size(w * 0.76f, h * 0.62f))
    }
}

/**
 * An object with no picture (an album, a song, a video, an event…): the gray in its shape with
 * the symbol for what it is in the middle, in the same slightly different gray as the person.
 */
@Composable
fun ObjectPlaceholder(icon: ImageVector, modifier: Modifier = Modifier) {
    val bg = placeholderGray()
    Box(modifier.background(bg), contentAlignment = Alignment.Center) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f).compositeOver(bg),
            modifier = Modifier.fillMaxSize(0.46f),
        )
    }
}

/**
 * A picture over its placeholder: the gray with [icon] (or the person, for [person]) shows
 * while it loads and stays if there's no picture or it fails. The caller sizes and clips it.
 */
@Composable
fun ArtworkImage(
    url: String?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    person: Boolean = false,
) {
    Box(modifier) {
        when {
            person -> PersonPlaceholder(Modifier.fillMaxSize())
            icon != null -> ObjectPlaceholder(icon, Modifier.fillMaxSize())
            else -> Box(Modifier.fillMaxSize().background(placeholderGray()))
        }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * A user's picture, or [PersonPlaceholder] when they have none (or while it loads). The caller
 * sizes it; it's a circle unless [shape] says otherwise.
 */
@Composable
fun UserPicture(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
    group: Boolean = false,
) {
    Box(modifier.clip(shape)) {
        PersonPlaceholder(Modifier.fillMaxSize(), group = group)
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
