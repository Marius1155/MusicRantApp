package app.musicrant.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.musicrant.feature.profile.UsernameStatus

/** Shown once after a social signup: choose a username + display name, then continue to the
 * cold-start rating flow. [onDone] fires after the choices are saved. */
@Composable
fun ProfileSetupScreen(viewModel: ProfileSetupViewModel, onDone: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Set up your profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Pick a username and how your name shows up. You can change these later.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = ui.username, onValueChange = viewModel::setUsername,
                label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                prefix = { Text("@") },
                isError = ui.usernameStatus == UsernameStatus.TAKEN || ui.usernameStatus == UsernameStatus.INVALID,
                supportingText = {
                    when (ui.usernameStatus) {
                        UsernameStatus.CHECKING -> Text("Checking…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        UsernameStatus.AVAILABLE -> Text("Available", color = MaterialTheme.colorScheme.primary)
                        UsernameStatus.TAKEN -> Text("Already taken", color = MaterialTheme.colorScheme.error)
                        UsernameStatus.INVALID -> Text("3–30 letters, numbers or _", color = MaterialTheme.colorScheme.error)
                        UsernameStatus.UNCHANGED -> {}
                    }
                },
            )
            OutlinedTextField(
                value = ui.displayName, onValueChange = viewModel::setDisplayName,
                label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { viewModel.save(onDone) },
                enabled = !ui.saving && ui.usernameStatus != UsernameStatus.CHECKING,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
            ) {
                Text(if (ui.saving) "Saving…" else "Continue")
            }
        }
    }
}
