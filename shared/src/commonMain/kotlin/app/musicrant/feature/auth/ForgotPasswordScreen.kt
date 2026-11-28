package app.musicrant.feature.auth

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.musicrant.core.Validators
import app.musicrant.ui.components.AppTextField
import app.musicrant.ui.components.AuthScaffold
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.PrimaryButton

@Composable
fun ForgotPasswordScreen(
    ui: AuthUiState,
    onSubmit: (email: String) -> Unit,
    onBack: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    val emailValid = email.isBlank() || Validators.emailLooksValid(email)

    AuthScaffold(
        title = "Reset your password",
        subtitle = "Enter your email and we'll send a reset code.",
    ) {
        ErrorBanner(ui.error)
        AppTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email",
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done,
            isError = !emailValid,
            supporting = if (!emailValid) "Enter a valid email." else null,
            enabled = !ui.loading,
        )
        PrimaryButton(
            text = "Send reset code",
            onClick = { onSubmit(email) },
            enabled = Validators.emailLooksValid(email),
            loading = ui.loading,
        )
        TextButton(onClick = onBack, enabled = !ui.loading) {
            Text("Back to log in")
        }
    }
}
