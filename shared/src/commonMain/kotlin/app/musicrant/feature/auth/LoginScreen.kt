package app.musicrant.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.musicrant.core.social.SocialProvider
import app.musicrant.ui.components.AppTextField
import app.musicrant.ui.components.AuthScaffold
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.PasswordField
import app.musicrant.ui.components.PrimaryButton
import app.musicrant.ui.components.SocialButtons

@Composable
fun LoginScreen(
    ui: AuthUiState,
    appleAvailable: Boolean,
    onLogin: (identifier: String, password: String) -> Unit,
    onSocial: (SocialProvider) -> Unit,
    onSignup: () -> Unit,
    onForgotPassword: () -> Unit,
) {
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val canSubmit = identifier.isNotBlank() && password.isNotBlank()

    AuthScaffold(title = "Welcome back", subtitle = "Log in to MusicRANT") {
        ErrorBanner(ui.error)
        AppTextField(
            value = identifier,
            onValueChange = { identifier = it },
            label = "Email or username",
            keyboardType = KeyboardType.Email,
            enabled = !ui.loading,
        )
        PasswordField(
            value = password,
            onValueChange = { password = it },
            imeAction = ImeAction.Done,
            enabled = !ui.loading,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onForgotPassword, enabled = !ui.loading) {
                Text("Forgot password?")
            }
        }
        PrimaryButton(
            text = "Log in",
            onClick = { onLogin(identifier, password) },
            enabled = canSubmit,
            loading = ui.loading,
        )
        if (ui.loginChallenged) CaptchaNotice()
        SocialButtons(appleAvailable = appleAvailable, enabled = !ui.loading, onProvider = onSocial)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("New here?", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onSignup, enabled = !ui.loading) {
                Text("Create an account")
            }
        }
    }
}
