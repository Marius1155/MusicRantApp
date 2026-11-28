package app.musicrant.feature.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.ui.components.SectionTitle
import app.musicrant.ui.theme.AppIcons

/**
 * The admin hub. Everything staff can do hangs off here, with the queue depths on the rows so
 * it's obvious what needs attention before you tap anything.
 */
@Composable
fun AdminHomeScreen(
    viewModel: AdminHomeViewModel,
    isSuperuser: Boolean,
    onBack: () -> Unit,
    onOpenCovers: () -> Unit,
    onOpenReports: (String) -> Unit,
    onOpenUsers: () -> Unit,
    onOpenAudit: () -> Unit,
    onOpenContributors: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val o = ui.overview

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader("Admin", onBack)

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                ui.error?.let { AdminBanner(it, isError = true, onDismiss = viewModel::load) }

                if (ui.loading) {
                    AdminLoading()
                    return@Column
                }

                SectionTitle("Moderation")
                AdminCard {
                    AdminNavRow(
                        AppIcons.Image, "Album covers",
                        "Approve, reject, or swap in your own artwork.",
                        badge = o.pendingCovers, onClick = onOpenCovers,
                    )
                    AdminRowDivider()
                    AdminNavRow(
                        AppIcons.Flag, "Reports",
                        "Posts, messages and profiles people flagged.",
                        badge = o.pendingModerationReports,
                        onClick = { onOpenReports("moderation") },
                    )
                    AdminRowDivider()
                    AdminNavRow(
                        AppIcons.Disc, "Catalog reports",
                        "Wrong data on albums, songs and artists.",
                        badge = o.pendingDataReports,
                        onClick = { onOpenReports("data") },
                    )
                }

                SectionTitle("People")
                AdminCard {
                    AdminNavRow(
                        AppIcons.Person, "Find a user",
                        "Suspend, close, or hand out free premium.",
                        onClick = onOpenUsers,
                    )
                    AdminRowDivider()
                    AdminNavRow(
                        AppIcons.Movie, "Contributors",
                        "People adding lots of videos today, and who you've approved.",
                        badge = o.pendingContributors, onClick = onOpenContributors,
                    )
                    AdminRowDivider()
                    AdminNavRow(
                        AppIcons.History, "Admin log",
                        "Every staff action, newest first.",
                        onClick = onOpenAudit,
                    )
                }

                SectionTitle("At a glance")
                AdminCard {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Stat("Suspended", o.suspendedUsers, Modifier.weight(1f))
                        Stat("On free premium", o.compedUsers, Modifier.weight(1f))
                        Stat("Merge queue", o.pendingSongMerges, Modifier.weight(1f))
                    }
                }

                if (!isSuperuser) {
                    Text(
                        "Some actions - changing roles - are superuser only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$value", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
