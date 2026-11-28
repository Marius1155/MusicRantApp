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
import app.musicrant.ui.components.PasswordField
import app.musicrant.ui.components.PrimaryButton

private const val CODE_LEN = 6

@Composable
fun ResetPasswordScreen(
    email: String,
    ui: AuthUiState,
    onSubmit: (code: String, password: String, passwordConfirm: String) -> Unit,
    onBack: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val passwordError = if (password.isBlank()) null else Validators.passwordError(password)
    val confirmMismatch = confirm.isNotBlank() && confirm != password
    val canSubmit = code.length == CODE_LEN && passwordError == null && password.isNotBlank() && confirm == password

    AuthScaffold(
        title = "Set a new password",
        subtitle = "Enter the code we sent to $email and your new password.",
    ) {
        ErrorBanner(ui.error)
        AppTextField(
            value = code,
            onValueChange = { input -> code = input.filter { it.isDigit() }.take(CODE_LEN) },
            label = "Reset code",
            keyboardType = KeyboardType.NumberPassword,
            enabled = !ui.loading,
        )
        PasswordField(
            value = password,
            onValueChange = { password = it },
            label = "New password",
            imeAction = ImeAction.Next,
            isError = passwordError != null,
            supporting = passwordError ?: "At least 8 characters, with a letter and a number.",
            enabled = !ui.loading,
        )
        PasswordField(
            value = confirm,
            onValueChange = { confirm = it },
            label = "Confirm new password",
            imeAction = ImeAction.Done,
            isError = confirmMismatch,
            supporting = if (confirmMismatch) "Passwords don't match." else null,
            enabled = !ui.loading,
        )
        PrimaryButton(
            text = "Reset password",
            onClick = { onSubmit(code, password, confirm) },
            enabled = canSubmit,
            loading = ui.loading,
        )
        TextButton(onClick = onBack, enabled = !ui.loading) {
            Text("Back to log in")
        }
    }
}
