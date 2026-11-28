package app.musicrant.feature.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * Logged-out navigation host. Keeps its own back stack and clears the shared
 * error whenever the visible screen changes.
 */
@Composable
fun AuthFlow(viewModel: AuthViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val backStack = remember { mutableStateListOf<AuthDestination>(AuthDestination.Login) }
    val current = backStack.last()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun push(dest: AuthDestination) {
        viewModel.clearError()
        backStack.add(dest)
    }

    fun popTo(dest: AuthDestination) {
        viewModel.clearError()
        backStack.clear()
        backStack.add(dest)
    }

    LaunchedEffect(ui.notice) {
        ui.notice?.let {
            snackbar.showSnackbar(it)
            viewModel.clearNotice()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.padding(padding)) {
        when (val dest = current) {
            AuthDestination.Login -> LoginScreen(
                ui = ui,
                appleAvailable = viewModel.appleAvailable,
                onLogin = viewModel::login,
                onSocial = viewModel::continueWith,
                onSignup = { push(AuthDestination.Signup) },
                onForgotPassword = { push(AuthDestination.ForgotPassword) },
            )

            AuthDestination.Signup -> SignupScreen(
                ui = ui,
                appleAvailable = viewModel.appleAvailable,
                onSignup = { email, username, password, confirm, displayName ->
                    viewModel.signup(email, username, password, confirm, displayName) { pendingEmail ->
                        push(AuthDestination.VerifyEmail(pendingEmail))
                    }
                },
                onSocial = viewModel::continueWith,
                onBackToLogin = { popTo(AuthDestination.Login) },
            )

            is AuthDestination.VerifyEmail -> VerifyEmailScreen(
                email = dest.email,
                ui = ui,
                onVerify = { code -> viewModel.verifyEmail(dest.email, code) },
                onResend = { viewModel.resendCode(dest.email) },
                onBackToLogin = { popTo(AuthDestination.Login) },
            )

            AuthDestination.ForgotPassword -> ForgotPasswordScreen(
                ui = ui,
                onSubmit = { email ->
                    viewModel.forgotPassword(email) { sentTo ->
                        push(AuthDestination.ResetPassword(sentTo))
                    }
                },
                onBack = { popTo(AuthDestination.Login) },
            )

            is AuthDestination.ResetPassword -> ResetPasswordScreen(
                email = dest.email,
                ui = ui,
                onSubmit = { code, password, confirm ->
                    viewModel.resetPassword(dest.email, code, password, confirm) {
                        popTo(AuthDestination.Login)
                        scope.launch { snackbar.showSnackbar("Password reset. Please log in.") }
                    }
                },
                onBack = { popTo(AuthDestination.Login) },
            )
        }
        }
    }
}
