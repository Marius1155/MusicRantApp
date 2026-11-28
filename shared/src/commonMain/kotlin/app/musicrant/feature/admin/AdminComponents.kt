package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.musicrant.data.admin.AdminUser
import app.musicrant.data.admin.PremiumSource
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

/** The header every admin screen shares: back, centred title, optional trailing action. */
@Composable
fun AdminHeader(title: String, onBack: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            AppIcons.Back, size = 24.dp,
            modifier = Modifier.clickable(onClick = onBack).padding(8.dp),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing() else Spacer(Modifier.size(40.dp))
    }
}

/** The grouped card the settings screen uses, so admin pages sit in the same visual language. */
@Composable
fun AdminCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
    ) {
        content()
    }
}

@Composable
fun AdminRowDivider() = Box(
    Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
)

/** A tappable row with an icon, a title and an optional count badge on the right. */
@Composable
fun AdminNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badge: Int? = null,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(icon, size = 20.dp, tint = if (danger) tint else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = tint)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (badge != null && badge > 0) CountBadge(badge)
        AppIcon(AppIcons.ChevronRight, size = 16.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A queue depth. Zero is never drawn: an empty queue shouldn't look like something to do. */
@Composable
fun CountBadge(count: Int) {
    Text(
        if (count > 99) "99+" else "$count",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** A small coloured pill: account state, premium provenance, report category. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * How this user got their tier. Free-for-admins is deliberately the loudest of the three, since
 * mistaking a comp for revenue is the expensive error.
 */
@Composable
fun PremiumSourcePill(user: AdminUser) {
    if (user.premiumSource == PremiumSource.NONE) return
    val color = when (user.premiumSource) {
        PremiumSource.ADMIN_FREE -> MaterialTheme.colorScheme.tertiary
        PremiumSource.PAID_DISCOUNT, PremiumSource.FOUNDER_RATE -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val label = when {
        user.hasLifetimeComp -> "Free (admin, forever)"
        else -> user.premiumSourceLabel
    }
    StatusPill(label, color)
}

@Composable
fun AdminBanner(text: String, isError: Boolean, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            )
            .clickable(onClick = onDismiss)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        AppIcon(AppIcons.Close, size = 16.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AdminEmpty(text: String) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(AppIcons.Check, size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AdminLoading() = Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
    CircularProgressIndicator()
}

/** The reason field every destructive admin action asks for. */
@Composable
fun ReasonField(value: String, onValueChange: (String) -> Unit, label: String = "Reason (optional)") {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
