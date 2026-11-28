package app.musicrant.feature.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.musicrant.data.admin.AdminAction
import app.musicrant.data.admin.AdminRepository
import app.musicrant.feature.messaging.relativeTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuditLogUiState(
    val loading: Boolean = true,
    val entries: List<AdminAction> = emptyList(),
    val error: String? = null,
)

class AuditLogViewModel(private val repo: AdminRepository) : ViewModel() {

    private val _ui = MutableStateFlow(AuditLogUiState())
    val ui: StateFlow<AuditLogUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            runCatching { repo.audit() }
                .onSuccess { page ->
                    _ui.update { it.copy(loading = false, entries = page.items, error = null) }
                }
                .onFailure {
                    _ui.update { it.copy(loading = false, error = "Couldn't load the admin log.") }
                }
        }
    }
}

/** Every staff action, newest first. Append-only on the server, so this is the record of record. */
@Composable
fun AuditLogScreen(viewModel: AuditLogViewModel, onBack: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            AdminHeader("Admin log", onBack)

            ui.error?.let { AdminBanner(it, isError = true, onDismiss = viewModel::load) }

            when {
                ui.loading -> AdminLoading()
                ui.entries.isEmpty() -> AdminEmpty("Nothing logged yet.")
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(ui.entries, key = { it.id }) { entry -> AuditRow(entry) }
                }
            }
        }
    }
}

@Composable
private fun AuditRow(entry: AdminAction) {
    AdminCard {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    entry.action,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${entry.targetType} #${entry.targetId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.detail?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                entry.adminUsername?.let {
                    Text("@$it", style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    relativeTime(entry.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
