package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.musicrant.data.admin.AdminAction
import app.musicrant.data.admin.AdminUser
import app.musicrant.data.admin.PremiumSource
import app.musicrant.data.admin.SuspensionDurations
import app.musicrant.feature.messaging.relativeTime
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.ExperimentalTime

/** Comp lengths offered instead of a date picker; "Forever" is the one that never lapses. */
private val COMP_LENGTHS = listOf(
    "Forever" to null,
    "30 days" to 30,
    "90 days" to 90,
    "1 year" to 365,
)

private val ROLES = listOf("user" to "User", "admin" to "Admin", "superuser" to "Superuser")

/** Everything an admin can do to one account, on top of what that account currently is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserActionSheet(
    user: AdminUser,
    history: List<AdminAction>,
    working: Boolean,
    message: String?,
    error: String?,
    isSuperuser: Boolean,
    onDismiss: () -> Unit,
    onOpenProfile: () -> Unit,
    onSuspend: (duration: String, reason: String?) -> Unit,
    onUnsuspend: () -> Unit,
    onClose: (reason: String?) -> Unit,
    onReopen: () -> Unit,
    onGrantComp: (tier: String, lifetime: Boolean, expiresAt: String?, reason: String?) -> Unit,
    onRevokeComp: () -> Unit,
    onSetRole: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Header(user, onOpenProfile)

            (message ?: error)?.let { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
            }
            if (working) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                }
            }

            PremiumPanel(user, enabled = !working, onGrantComp = onGrantComp, onRevokeComp = onRevokeComp)
            SuspensionPanel(user, enabled = !working, onSuspend = onSuspend, onUnsuspend = onUnsuspend)
            AccountPanel(user, enabled = !working, onClose = onClose, onReopen = onReopen)

            if (isSuperuser) RolePanel(user, enabled = !working, onSetRole = onSetRole)

            if (history.isNotEmpty()) HistoryPanel(history)
        }
    }
}

@Composable
private fun Header(user: AdminUser, onOpenProfile: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                user.displayName?.takeIf { it.isNotBlank() } ?: user.username,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (user.isStaff) {
                AppIcon(AppIcons.Shield, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Text(
            "@${user.username} · ${user.email} · id ${user.id}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (user.isSuspended) StatusPill("Suspended", MaterialTheme.colorScheme.error)
            if (user.isClosed) StatusPill("Closed", MaterialTheme.colorScheme.error)
            if (!user.isVerified) StatusPill("Unverified", MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "View profile",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onOpenProfile),
        )
    }
}

/** Tier, where it came from, and the controls to give or take free premium. */
@OptIn(ExperimentalTime::class)
@Composable
private fun PremiumPanel(
    user: AdminUser,
    enabled: Boolean,
    onGrantComp: (String, Boolean, String?, String?) -> Unit,
    onRevokeComp: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var tierIndex by remember { mutableStateOf(1) }   // DEAFENING by default
    var lengthIndex by remember { mutableStateOf(0) } // Forever by default
    var reason by remember { mutableStateOf("") }

    Panel("Premium") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(Tiers.label(user.subscriptionTier), style = MaterialTheme.typography.bodyLarge)
            PremiumSourcePill(user)
        }

        // Spell out what the tier actually costs them - the whole point of the provenance flag.
        Text(
            premiumDetail(user),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (user.premiumSource == PremiumSource.ADMIN_FREE) {
            SheetButton("Remove free premium", MaterialTheme.colorScheme.error, enabled, onRevokeComp)
        } else {
            SheetButton(
                if (expanded) "Cancel" else "Give free premium",
                MaterialTheme.colorScheme.tertiary, enabled,
            ) { expanded = !expanded }
        }

        if (expanded && user.premiumSource != PremiumSource.ADMIN_FREE) {
            Text("Tier", style = MaterialTheme.typography.labelMedium)
            SegmentedPills(
                options = listOf("LOUD", "DEAFENING"),
                selectedIndex = tierIndex,
                onSelect = { tierIndex = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("For how long", style = MaterialTheme.typography.labelMedium)
            SegmentedPills(
                options = COMP_LENGTHS.map { it.first },
                selectedIndex = lengthIndex,
                onSelect = { lengthIndex = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (COMP_LENGTHS[lengthIndex].second == null)
                    "They keep it for good - no charge, no renewal, until you turn it off."
                else "They keep it free until then, and drop back to free on their own.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReasonField(reason, { reason = it })
            SheetButton("Confirm", MaterialTheme.colorScheme.primary, enabled) {
                val days = COMP_LENGTHS[lengthIndex].second
                onGrantComp(
                    if (tierIndex == 0) Tiers.BASIC else Tiers.PRO,
                    days == null,
                    days?.let { isoDaysFromNow(it) },
                    reason,
                )
                expanded = false
                reason = ""
            }
        }
    }
}

@Composable
private fun SuspensionPanel(
    user: AdminUser,
    enabled: Boolean,
    onSuspend: (String, String?) -> Unit,
    onUnsuspend: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var durationIndex by remember { mutableStateOf(2) } // 7 days, the middle of the road
    var reason by remember { mutableStateOf("") }

    Panel("Suspension") {
        if (user.isSuspended) {
            Text(
                buildString {
                    append(
                        if (user.suspendedUntil == null) "Suspended permanently"
                        else "Suspended until ${shortDate(user.suspendedUntil)}"
                    )
                    user.suspendedByUsername?.let { append(" by @$it") }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            user.suspensionReason?.let {
                Text(
                    "\"$it\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SheetButton("Lift the suspension", MaterialTheme.colorScheme.primary, enabled, onUnsuspend)
        } else {
            Text(
                "The account keeps its content but can't sign in. Sessions end immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SheetButton(
                if (expanded) "Cancel" else "Suspend this account",
                MaterialTheme.colorScheme.error, enabled,
            ) { expanded = !expanded }

            if (expanded) {
                SegmentedPills(
                    options = SuspensionDurations.OPTIONS.map { it.second },
                    selectedIndex = durationIndex,
                    onSelect = { durationIndex = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                ReasonField(reason, { reason = it }, "Reason (shown to them)")
                SheetButton("Confirm suspension", MaterialTheme.colorScheme.error, enabled) {
                    onSuspend(SuspensionDurations.OPTIONS[durationIndex].first, reason)
                    expanded = false
                    reason = ""
                }
            }
        }
    }
}

@Composable
private fun AccountPanel(
    user: AdminUser,
    enabled: Boolean,
    onClose: (String?) -> Unit,
    onReopen: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    Panel("Account") {
        if (user.isClosed) {
            Text(
                "Closed ${relativeTime(user.deletedAt)} ago." +
                    (user.closedReason?.let { " \"$it\"" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Reopening is only possible until the purge job clears the account's data.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SheetButton("Reopen the account", MaterialTheme.colorScheme.primary, enabled, onReopen)
        } else {
            Text(
                "Closing deactivates the account and queues it for deletion, the same as the " +
                    "user asking to leave.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SheetButton(
                if (expanded) "Cancel" else "Close this account",
                MaterialTheme.colorScheme.error, enabled,
            ) { expanded = !expanded }
            if (expanded) {
                ReasonField(reason, { reason = it })
                SheetButton("Confirm - close the account", MaterialTheme.colorScheme.error, enabled) {
                    onClose(reason)
                    expanded = false
                    reason = ""
                }
            }
        }
    }
}

@Composable
private fun RolePanel(user: AdminUser, enabled: Boolean, onSetRole: (String) -> Unit) {
    val current = ROLES.indexOfFirst { it.first == user.role }.coerceAtLeast(0)
    Panel("Role") {
        Text(
            "Admins moderate content. Superusers can also change roles.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SegmentedPills(
            options = ROLES.map { it.second },
            selectedIndex = current,
            onSelect = { if (enabled && it != current) onSetRole(ROLES[it].first) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HistoryPanel(history: List<AdminAction>) {
    Panel("Admin history") {
        history.take(8).forEach { entry ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(entry.action, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    entry.detail?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    "${entry.adminUsername?.let { "@$it " } ?: ""}${relativeTime(entry.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// building blocks

@Composable
private fun Panel(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun SheetButton(label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = if (enabled) color else color.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 12.dp),
    )
}

/** The one-line explanation of what this user's premium costs them. */
private fun premiumDetail(user: AdminUser): String = when (user.premiumSource) {
    PremiumSource.ADMIN_FREE -> buildString {
        append(
            if (user.subscriptionExpiresAt == null) "Granted free, no end date"
            else "Granted free until ${shortDate(user.subscriptionExpiresAt)}"
        )
        user.compedByUsername?.let { append(" by @$it") }
        user.compReason?.let { append(" · \"$it\"") }
    }
    PremiumSource.FOUNDER_RATE -> "Paying the grandfathered founder rate."
    PremiumSource.PAID_DISCOUNT ->
        "Bought at a discount" + (user.purchaseOfferCode?.let { " (offer $it)" } ?: "") +
            (priceText(user)?.let { " · $it" } ?: "")
    PremiumSource.PAID_FULL -> "Paying full price" + (priceText(user)?.let { " · $it" } ?: "") + "."
    PremiumSource.TRIAL -> "On the free trial" +
        (user.subscriptionExpiresAt?.let { ", ends ${shortDate(it)}" } ?: "") + "."
    else -> "No subscription."
}

private fun priceText(user: AdminUser): String? {
    val price = user.lastPurchasePrice ?: return null
    return "${user.lastPurchaseCurrency ?: ""} $price".trim()
}

@OptIn(ExperimentalTime::class)
private fun shortDate(iso: String?): String {
    if (iso.isNullOrBlank()) return "-"
    val ldt = runCatching {
        kotlinx.datetime.Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
    }.getOrNull() ?: return "-"
    return "${ldt.dayOfMonth}/${ldt.monthNumber}/${ldt.year}"
}

/** An absolute expiry the server will accept, [days] out from now. */
@OptIn(ExperimentalTime::class)
private fun isoDaysFromNow(days: Int): String = (Clock.System.now() + days.days).toString()
