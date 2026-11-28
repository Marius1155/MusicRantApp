package app.musicrant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.LocalIsDark

/**
 * The container color every [AppMenu] uses: the live app accent washed over the surface, the
 * same strength as the reviewed-object plate in a review card, made opaque so the menu doesn't
 * show the page through it.
 */
@Composable
fun appMenuColor(): Color {
    val wash = if (LocalIsDark.current) 0.22f else 0.14f
    return MaterialTheme.colorScheme.primary.copy(alpha = wash).compositeOver(MaterialTheme.colorScheme.surface)
}

/**
 * The app's popup menu: rounded, shadowed, and tinted with the current accent, so it recolors
 * along with everything else. Every long-press and overflow menu uses this.
 */
@Composable
fun AppMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = appMenuColor(),
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        modifier = modifier.widthIn(min = 200.dp),
    ) { content() }
}

/**
 * A row in an [AppMenu]: an [icon] (required, so no menu ships a bare label) and its name.
 * [destructive] tints it as a removal; [trailing] carries a badge or a check where needed.
 */
@Composable
fun AppMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val textColor = when {
        !enabled -> disabled
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconColor = when {
        !enabled -> disabled
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIcon(icon, size = 20.dp, tint = iconColor)
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                )
                trailing?.invoke()
            }
        },
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    )
}
