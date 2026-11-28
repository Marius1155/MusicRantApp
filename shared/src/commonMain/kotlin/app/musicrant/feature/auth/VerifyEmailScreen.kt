package app.musicrant.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.musicrant.ui.components.AppTextField
import app.musicrant.ui.components.AuthScaffold
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.PrimaryButton
import kotlinx.coroutines.delay

private const val CODE_LEN = 6
private const val RESEND_COOLDOWN = 60

@Composable
fun VerifyEmailScreen(
    email: String,
    ui: AuthUiState,
    onVerify: (code: String) -> Unit,
    onResend: () -> Unit,
    onBackToLogin: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var secondsLeft by remember { mutableStateOf(RESEND_COOLDOWN) }

    // Cooldown ticks down to 0; a successful resend restarts it via [ui.notice].
    LaunchedEffect(ui.notice) {
        if (ui.notice != null) secondsLeft = RESEND_COOLDOWN
    }
    LaunchedEffect(secondsLeft) {
        if (secondsLeft > 0) {
            delay(1000)
            secondsLeft -= 1
        }
    }

    val canVerify = code.length == CODE_LEN

    AuthScaffold(
        title = "Verify your email",
        subtitle = "We sent a 6-digit code to $email",
    ) {
        ErrorBanner(ui.error)
        AppTextField(
            value = code,
            onValueChange = { input -> code = input.filter { it.isDigit() }.take(CODE_LEN) },
            label = "Verification code",
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
            enabled = !ui.loading,
        )
        PrimaryButton(
            text = "Verify",
            onClick = { onVerify(code) },
            enabled = canVerify,
            loading = ui.loading,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (secondsLeft > 0) {
                Text("Resend in ${secondsLeft}s", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                TextButton(onClick = onResend, enabled = !ui.loading) {
                    Text("Resend code")
                }
            }
        }
        TextButton(onClick = onBackToLogin, enabled = !ui.loading) {
            Text("Back to log in")
        }
    }
}
