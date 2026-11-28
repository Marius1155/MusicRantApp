package app.musicrant.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.unit.em

private const val ICON_ID = "icon"

/**
 * Text with a leading inline icon, the way the old app wrote `Text(Image(...)) + Text(title)`:
 * the glyph flows with the first line and wraps/centers with it instead of sitting in its own
 * column, which matters for centered multi-line titles.
 */
@Composable
fun IconText(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val annotated = remember(text) {
        buildAnnotatedString {
            appendInlineContent(ICON_ID, "[icon]")
            append(" $text")
        }
    }
    val tint = if (color == Color.Unspecified) LocalContentColor.current else color
    val inline = remember(icon, tint) {
        mapOf(
            ICON_ID to InlineTextContent(
                Placeholder(1.05.em, 1.05.em, PlaceholderVerticalAlign.TextCenter),
            ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize()) },
        )
    }
    Text(
        annotated,
        modifier = modifier,
        color = color,
        style = style,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = inline,
    )
}
