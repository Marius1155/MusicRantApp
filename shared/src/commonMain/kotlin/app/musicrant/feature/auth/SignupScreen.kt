package app.musicrant.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import app.musicrant.core.Validators
import app.musicrant.core.social.SocialProvider
import app.musicrant.ui.components.AppTextField
import app.musicrant.ui.components.AuthScaffold
import app.musicrant.ui.components.ErrorBanner
import app.musicrant.ui.components.PasswordField
import app.musicrant.ui.components.PrimaryButton
import app.musicrant.ui.components.SocialButtons

@Composable
fun SignupScreen(
    ui: AuthUiState,
    appleAvailable: Boolean,
    onSignup: (email: String, username: String, password: String, passwordConfirm: String, displayName: String?) -> Unit,
    onSocial: (SocialProvider) -> Unit,
    onBackToLogin: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val emailValid = email.isBlank() || Validators.emailLooksValid(email)
    val usernameError = if (username.isBlank()) null else Validators.usernameError(username)
    val passwordError = if (password.isBlank()) null else Validators.passwordError(password)
    val confirmMismatch = confirm.isNotBlank() && confirm != password

    val canSubmit = Validators.emailLooksValid(email) &&
        usernameError == null && username.isNotBlank() &&
        passwordError == null && password.isNotBlank() &&
        confirm == password

    AuthScaffold(title = "Create your account", subtitle = "Join the loudest music community") {
        ErrorBanner(ui.error)
        AppTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email",
            keyboardType = KeyboardType.Email,
            isError = !emailValid,
            supporting = if (!emailValid) "Enter a valid email." else null,
            enabled = !ui.loading,
        )
        AppTextField(
            value = username,
            onValueChange = { username = it },
            label = "Username",
            isError = usernameError != null,
            supporting = usernameError ?: "3-30 chars: letters, numbers, '_' and '.'",
            enabled = !ui.loading,
        )
        AppTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = "Display name (optional)",
            enabled = !ui.loading,
        )
        PasswordField(
            value = password,
            onValueChange = { password = it },
            imeAction = ImeAction.Next,
            isError = passwordError != null,
            supporting = passwordError ?: "At least 8 characters, with a letter and a number.",
            enabled = !ui.loading,
        )
        PasswordField(
            value = confirm,
            onValueChange = { confirm = it },
            label = "Confirm password",
            imeAction = ImeAction.Done,
            isError = confirmMismatch,
            supporting = if (confirmMismatch) "Passwords don't match." else null,
            enabled = !ui.loading,
        )
        PrimaryButton(
            text = "Sign up",
            onClick = { onSignup(email, username, password, confirm, displayName.ifBlank { null }) },
            enabled = canSubmit,
            loading = ui.loading,
        )
        if (ui.captchaActive) CaptchaNotice()
        SocialButtons(appleAvailable = appleAvailable, enabled = !ui.loading, onProvider = onSocial)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Already have an account?", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onBackToLogin, enabled = !ui.loading) {
                Text("Log in")
            }
        }
    }
}

/**
 * Stands in for the hCaptcha badge, which the challenge page hides: the widget is invisible so
 * most people never see it work, and hCaptcha's terms ask for the attribution regardless.
 */
@Composable
internal fun CaptchaNotice() {
    val underline = SpanStyle(textDecoration = TextDecoration.Underline)
    Text(
        text = buildAnnotatedString {
            append("Protected by hCaptcha. Its ")
            withLink(LinkAnnotation.Url("https://www.hcaptcha.com/privacy")) {
                withStyle(underline) { append("Privacy Policy") }
            }
            append(" and ")
            withLink(LinkAnnotation.Url("https://www.hcaptcha.com/terms")) {
                withStyle(underline) { append("Terms of Service") }
            }
            append(" apply.")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}
