package app.musicrant.feature.profile

import app.musicrant.core.ads.Ads
import androidx.compose.runtime.collectAsState

import app.musicrant.core.platform.platformInfo
import app.musicrant.core.platform.openUrl
import org.koin.compose.koinInject
import app.musicrant.feature.messaging.EditQuickReactionsSheet
import app.musicrant.data.messaging.QuickReactionsStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.profile.RelationshipUser
import app.musicrant.ui.components.SectionTitle
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.components.TierMark
import app.musicrant.ui.components.Tiers
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import app.musicrant.ui.theme.ThemeController
import app.musicrant.ui.theme.ThemeMode

private val MENTION_POLICIES = listOf(
    "EVERYONE" to "Everyone",
    "FOLLOWING" to "People I follow",
    "NOBODY" to "No one",
)

/**
 * The full settings page: what reaches you (push, per-type notifications, email), who can reach
 * you (mentions, blocks, mutes), how the app looks, and the account itself — password, sessions,
 * sign-out and deletion. Grouped into cards so the long list stays scannable.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    themeController: ThemeController,
    currentTier: String,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onEditColors: () -> Unit,
    onSetTier: (String) -> Unit,
    isStaff: Boolean,
    onOpenAdmin: () -> Unit,
    onLogout: () -> Unit,
    onAccountDeleted: () -> Unit,
    email: String = "",
    /** Re-fetch the signed-in account (after an email change). */
    onAccountChanged: () -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val themeMode by themeController.mode.collectAsStateWithLifecycle()
    var passwordDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var emailDialog by remember { mutableStateOf(false) }
    var logoutAllDialog by remember { mutableStateOf(false) }
    var reactionsSheet by remember { mutableStateOf(false) }
    val quickReactions: QuickReactionsStore = koinInject()
    val reactions by quickReactions.emojis.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(AppIcons.Back, size = 24.dp, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
                Text(
                    "Settings",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(40.dp))
            }

            if (ui.loading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                (ui.message ?: ui.error)?.let { note ->
                    Banner(note, isError = ui.error != null, onDismiss = viewModel::clearMessages)
                }

                if (isStaff) {
                    SectionTitle("Staff")
                    SettingsCard {
                        ActionRow(
                            AppIcons.Shield, "Admin tools",
                            "Covers, reports, accounts and premium.",
                            onClick = onOpenAdmin,
                        )
                    }
                }

                SectionTitle("Notifications")
                SettingsCard {
                    ToggleRow(
                        AppIcons.Notifications, "Push notifications",
                        "Turn everything off in one go.",
                        ui.settings.pushEnabled, viewModel::setPushEnabled,
                    )
                    RowDivider()
                    ToggleRow(AppIcons.Heart, "Likes", null, ui.settings.notifLikes, viewModel::setLikes, ui.settings.pushEnabled)
                    RowDivider()
                    ToggleRow(AppIcons.Comment, "Replies", null, ui.settings.notifReplies, viewModel::setReplies, ui.settings.pushEnabled)
                    RowDivider()
                    ToggleRow(AppIcons.Repeat, "Reposts", null, ui.settings.notifReposts, viewModel::setReposts, ui.settings.pushEnabled)
                    RowDivider()
                    ToggleRow(AppIcons.Person, "New followers", null, ui.settings.notifFollows, viewModel::setFollows, ui.settings.pushEnabled)
                    RowDivider()
                    ToggleRow(AppIcons.Comment, "Mentions", null, ui.settings.notifMentions, viewModel::setMentions, ui.settings.pushEnabled)
                    RowDivider()
                    ToggleRow(AppIcons.Mail, "Messages", null, ui.settings.notifMessages, viewModel::setMessages, ui.settings.pushEnabled)
                }

                SectionTitle("Privacy & safety")
                SettingsCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Who can @ mention me", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        SegmentedPills(
                            options = MENTION_POLICIES.map { it.second },
                            selectedIndex = MENTION_POLICIES.indexOfFirst { it.first == ui.settings.mentionPolicy }
                                .coerceAtLeast(0),
                            onSelect = { viewModel.setMentionPolicy(MENTION_POLICIES[it].first) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Mentions from anyone else still render, but as plain text — no link, no notification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RowDivider()
                    PeopleList(
                        icon = AppIcons.Close,
                        title = "Blocked accounts",
                        empty = "You haven't blocked anyone.",
                        people = ui.blocked,
                        actionLabel = "Unblock",
                        onAction = viewModel::unblock,
                    )
                    RowDivider()
                    PeopleList(
                        icon = AppIcons.Notifications,
                        title = "Muted accounts",
                        empty = "You haven't muted anyone.",
                        people = ui.muted,
                        actionLabel = "Unmute",
                        onAction = viewModel::unmute,
                    )
                    // Google requires a way back into the ad-consent form wherever it was shown.
                    val adPrivacyRequired by Ads.privacyOptionsRequired.collectAsState()
                    if (adPrivacyRequired) {
                        RowDivider()
                        ActionRow(AppIcons.Person, "Ad privacy choices", "Change whether ads can be personalized.", onClick = Ads::showPrivacyOptions)
                    }
                }

                SectionTitle("Appearance")
                SettingsCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Theme", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        SegmentedPills(
                            options = listOf("Light", "Dark", "System"),
                            selectedIndex = when (themeMode) {
                                ThemeMode.LIGHT -> 0
                                ThemeMode.DARK -> 1
                                ThemeMode.SYSTEM -> 2
                            },
                            onSelect = {
                                themeController.setMode(
                                    when (it) {
                                        0 -> ThemeMode.LIGHT
                                        1 -> ThemeMode.DARK
                                        else -> ThemeMode.SYSTEM
                                    },
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    RowDivider()
                    ActionRow(
                        AppIcons.Palette, "My colors", "Pick the palette your profile wears.",
                        onClick = onEditColors,
                        trailing = { TierMark(Tiers.PRO) },
                    )
                }

                SectionTitle("Account")
                SettingsCard {
                    ActionRow(AppIcons.Edit, "Edit profile", "Name, bio, pronouns, picture.", onEditProfile)
                    RowDivider()
                    ActionRow(AppIcons.Mail, "Email", email.ifBlank { "Change the address you sign in with." }, onClick = { emailDialog = true })
                    RowDivider()
                    if (ui.hasPassword) {
                        ActionRow(AppIcons.Person, "Change password", "Requires your current one.", onClick = { passwordDialog = true })
                    } else {
                        ActionRow(AppIcons.Person, "Set a password", "So you can also sign in with your email.", onClick = { passwordDialog = true })
                    }
                    RowDivider()
                    ToggleRow(
                        AppIcons.Mail, "Product emails",
                        "News and occasional updates. Never your activity.",
                        ui.settings.emailMarketing, viewModel::setEmailMarketing,
                    )
                    RowDivider()
                    DeviceList(ui.devices.map { Triple(it.id, it.deviceName ?: it.platform, it.platform) }, viewModel::revokeDevice)
                }

                SectionTitle("Messages")
                SettingsCard {
                    ActionRow(
                        AppIcons.Heart, "Quick reactions",
                        reactions.joinToString("  ") + "  · first one is double-tap",
                        onClick = { reactionsSheet = true },
                    )
                }

                SectionTitle("Subscription")
                SettingsCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your plan", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        SegmentedPills(
                            options = listOf("Free", "LOUD", "DEAFENING"),
                            selectedIndex = when (currentTier) {
                                Tiers.BASIC -> 1
                                Tiers.PRO -> 2
                                else -> 0
                            },
                            onSelect = { onSetTier(listOf(Tiers.FREE, Tiers.BASIC, Tiers.PRO)[it]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                SectionTitle("Danger zone")
                SettingsCard {
                    ActionRow(AppIcons.Back, "Log out", "You can sign back in any time.", onLogout)
                    RowDivider()
                    ActionRow(AppIcons.Logout, "Log out of all devices", "Every phone signed in to this account, this one too.", onClick = { logoutAllDialog = true })
                    RowDivider()
                    ActionRow(
                        AppIcons.Delete,
                        "Delete account",
                        "Permanently deletes your account and everything in it, right away.",
                        onClick = { deleteDialog = true },
                        danger = true,
                    )
                }

                SectionTitle("About")
                SettingsCard {
                    ActionRow(AppIcons.Mail, "Contact us", "Questions, feedback, problems.", onClick = { openUrl("https://musicrant.app/contact.html") })
                }
                val version = remember { platformInfo().appVersion }
                if (version.isNotBlank()) {
                    Text(
                        "MusicRANT $version",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                }
            }
        }
    }

    if (passwordDialog) {
        PasswordDialog(
            needsCurrent = ui.hasPassword,
            onDismiss = { passwordDialog = false },
            onSubmit = { current, new, confirm ->
                if (ui.hasPassword) viewModel.changePassword(current, new, confirm) else viewModel.setPassword(new, confirm)
                passwordDialog = false
            },
        )
    }
    if (emailDialog || ui.pendingEmail != null) {
        EmailChangeDialog(
            needsPassword = ui.hasPassword,
            pendingEmail = ui.pendingEmail,
            onRequest = { newEmail, password -> viewModel.requestEmailChange(newEmail, password); emailDialog = false },
            onVerify = { code -> viewModel.verifyEmailChange(code, onAccountChanged) },
            onDismiss = { emailDialog = false; viewModel.cancelEmailChange() },
        )
    }
    if (logoutAllDialog) {
        AlertDialog(
            onDismissRequest = { logoutAllDialog = false },
            title = { Text("Log out everywhere?") },
            text = { Text("Every device signed in to your account is signed out, including this one.") },
            confirmButton = {
                TextButton(onClick = { logoutAllDialog = false; viewModel.logoutEverywhere(onLogout) }) {
                    Text("Log out all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { logoutAllDialog = false }) { Text("Cancel") } },
        )
    }
    if (reactionsSheet) {
        EditQuickReactionsSheet(current = reactions, onSave = quickReactions::set, onDismiss = { reactionsSheet = false })
    }
    if (deleteDialog) {
        DeleteAccountDialog(
            username = ui.username,
            needsPassword = ui.hasPassword,
            onDismiss = { deleteDialog = false },
            onConfirm = { password, typed ->
                deleteDialog = false
                viewModel.deleteAccount(password, typed, onAccountDeleted)
            },
        )
    }
}

// MARK: building blocks

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
    ) {
        content()
    }
}

@Composable
private fun RowDivider() = Box(
    Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
)

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(
            icon,
            size = 20.dp,
            tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked && enabled, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    danger: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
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
        trailing?.invoke()
        AppIcon(AppIcons.ChevronRight, size = 16.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Blocked/muted lists live inline — they're short, and hiding them behind another push is worse. */
@Composable
private fun PeopleList(
    icon: ImageVector,
    title: String,
    empty: String,
    people: List<RelationshipUser>,
    actionLabel: String,
    onAction: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(icon, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                "${people.size}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppIcon(
                if (expanded) AppIcons.ArrowUp else AppIcons.ArrowDown,
                size = 16.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            if (people.isEmpty()) {
                Text(
                    empty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 52.dp, end = 14.dp, bottom = 12.dp),
                )
            } else {
                people.forEach { person ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 52.dp, end = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                person.displayName?.takeIf { it.isNotBlank() } ?: person.username,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "@${person.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            actionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onAction(person.id) }.padding(6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceList(devices: List<Triple<Long, String, String>>, onRevoke: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(AppIcons.Check, size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text("Signed-in devices", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Sign out anywhere you don't recognise.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${devices.size}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppIcon(
                if (expanded) AppIcons.ArrowUp else AppIcons.ArrowDown,
                size = 16.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            devices.forEach { (id, name, platform) ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 52.dp, end = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            platform,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Sign out",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable { onRevoke(id) }.padding(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Banner(text: String, isError: Boolean, onDismiss: () -> Unit) {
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
private fun PasswordDialog(needsCurrent: Boolean, onDismiss: () -> Unit, onSubmit: (String, String, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (needsCurrent) "Change password" else "Set a password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (needsCurrent) PasswordField(current, { current = it }, "Current password")
                PasswordField(next, { next = it }, "New password")
                PasswordField(confirm, { confirm = it }, "Confirm new password")
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(current, next, confirm) },
                enabled = (!needsCurrent || current.isNotBlank()) && next.isNotBlank() && confirm.isNotBlank(),
            ) { Text(if (needsCurrent) "Change" else "Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Deletion is immediate and permanent (the server keeps no grace period), so it takes two
 * deliberate steps like GitHub's: the password, if the account has one, and the username
 * typed out. The button stays off until the name matches.
 */
@Composable
private fun DeleteAccountDialog(
    username: String,
    needsPassword: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (password: String?, typedUsername: String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    val nameMatches = username.isNotBlank() && typed.trim().removePrefix("@").equals(username, ignoreCase = true)
    val ready = nameMatches && (!needsPassword || password.isNotBlank())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your account permanently?") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "This deletes your account right away: your profile, posts, reviews, ratings, " +
                        "likes, follows, saved items and your messages. It can't be undone, and we can't restore it.",
                )
                Text(
                    "Replies other people wrote under your posts stay, under a post marked as deleted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Deleting your account doesn't cancel a subscription. Cancel it first in your " +
                        "App Store or Google Play subscription settings.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (needsPassword) PasswordField(password, { password = it }, "Your password")
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text("Type $username to confirm") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { onConfirm(password.ifBlank { null }, typed.trim()) }) {
                Text(
                    "Delete my account",
                    color = if (ready) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep my account") } },
    )
}

@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Change the sign-in email in two steps: the new address (and your password, if the account
 * has one), then the code sent to that address, which proves you own it.
 */
@Composable
private fun EmailChangeDialog(
    needsPassword: Boolean,
    pendingEmail: String?,
    onRequest: (String, String?) -> Unit,
    onVerify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pendingEmail == null) "Change email" else "Enter the code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pendingEmail == null) {
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("New email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (needsPassword) PasswordField(password, { password = it }, "Your password")
                } else {
                    Text("We sent a 6-digit code to $pendingEmail.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) }, label = { Text("Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (pendingEmail == null) {
                TextButton(
                    onClick = { onRequest(email, password.ifBlank { null }) },
                    enabled = email.contains('@') && (!needsPassword || password.isNotBlank()),
                ) { Text("Send code") }
            } else {
                TextButton(onClick = { onVerify(code) }, enabled = code.length == 6) { Text("Confirm") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
