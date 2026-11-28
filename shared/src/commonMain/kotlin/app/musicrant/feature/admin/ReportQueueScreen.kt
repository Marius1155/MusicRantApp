package app.musicrant.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.data.admin.AdminReport
import app.musicrant.feature.messaging.relativeTime
import app.musicrant.ui.components.SegmentedPills
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons

private val CATEGORIES = listOf("moderation" to "Moderation", "data" to "Catalog data")

/**
 * The report queue. Moderation reports resolve into a takedown; catalog-data reports don't -
 * resolving one only records that a human dealt with it, and the fix itself happens in the
 * database. The screen says so rather than implying an action it can't perform.
 */
@Composable
fun ReportQueueScreen(
    viewModel: ReportQueueViewModel,
    onBack: () -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenObject: (String, Long) -> Unit,
    onSuspendUser: (String) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader(if (ui.total > 0) "Reports (${ui.total})" else "Reports", onBack)

            SegmentedPills(
                options = CATEGORIES.map { it.second },
                selectedIndex = CATEGORIES.indexOfFirst { it.first == ui.category }.coerceAtLeast(0),
                onSelect = { viewModel.setCategory(CATEGORIES[it].first) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            (ui.message ?: ui.error)?.let { note ->
                AdminBanner(note, isError = ui.error != null, onDismiss = viewModel::clearMessages)
            }

            when {
                ui.loading -> AdminLoading()
                ui.reports.isEmpty() -> AdminEmpty(
                    if (ui.category == "data") "No catalog problems reported."
                    else "Nothing flagged right now."
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(ui.reports, key = { it.id }) { report ->
                        ReportCard(
                            report = report,
                            busy = ui.working == report.id,
                            enabled = ui.working == null,
                            onOpenTarget = {
                                if (report.contentType == "users") onOpenUser(report.objectId)
                                else onOpenObject(report.contentType, report.objectId)
                            },
                            onOpenReporter = { onOpenUser(report.reporterId) },
                            onSuspendAuthor = { report.targetUsername?.let(onSuspendUser) },
                            onResolve = { viewModel.resolve(report) },
                            onDismiss = { viewModel.dismiss(report) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    report: AdminReport,
    busy: Boolean,
    enabled: Boolean,
    onOpenTarget: () -> Unit,
    onOpenReporter: () -> Unit,
    onSuspendAuthor: () -> Unit,
    onResolve: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdminCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(report.contentType, MaterialTheme.colorScheme.secondary)
                if (report.reportCount > 1) {
                    StatusPill("${report.reportCount} reports", MaterialTheme.colorScheme.error)
                }
                Text(
                    relativeTime(report.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }

            // What was reported
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .clickable(onClick = onOpenTarget)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    report.targetPreview ?: "${report.contentType} #${report.objectId}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                report.targetUsername?.let {
                    Text(
                        "by @$it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                "\"${report.reason}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Reported by ${report.reporterUsername?.let { "@$it" } ?: "a deleted account"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onOpenReporter),
            )

            if (report.isDataReport) {
                Text(
                    "Resolving records the decision only - catalog fixes are made directly in the database.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (busy) {
                Box(Modifier.fillMaxWidth().padding(6.dp), Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip(
                        if (report.isDataReport) "Mark handled" else "Resolve & take down",
                        AppIcons.Check, MaterialTheme.colorScheme.primary,
                        Modifier.weight(1f), enabled, onResolve,
                    )
                    ActionChip(
                        "Dismiss", AppIcons.Close, MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.weight(1f), enabled, onDismiss,
                    )
                }
                // Suspension is deliberately its own decision, never a side effect of resolving.
                if (report.targetUsername != null && !report.isDataReport) {
                    ActionChip(
                        "Suspend the author", AppIcons.Block, MaterialTheme.colorScheme.error,
                        Modifier.fillMaxWidth(), enabled, onSuspendAuthor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, size = 16.dp, tint = if (enabled) color else color.copy(alpha = 0.5f))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) color else color.copy(alpha = 0.5f),
        )
    }
}
