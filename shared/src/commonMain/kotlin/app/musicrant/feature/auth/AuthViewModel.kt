package app.musicrant.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import app.musicrant.core.social.SocialProvider
import app.musicrant.core.social.SocialSignInResult
import app.musicrant.core.social.SocialSignIn
import app.musicrant.core.platform.CaptchaResult
import app.musicrant.core.platform.solveCaptcha
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.auth.SignupRequest
import app.musicrant.data.config.AppConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The challenge itself failed (not a dismissal) - surfaced as its own message. */
private class CaptchaFailure(message: String) : Exception(message)

data class AuthUiState(
    val loading: Boolean = false,
    val error: String? = null,
    /** One-shot success note, e.g. "Code sent". */
    val notice: String? = null,
    /** A challenge can actually run, so the signup screen owes hCaptcha its notice. */
    val captchaActive: Boolean = false,
    /** Login asked for a challenge, so the login screen owes the same notice. */
    val loginChallenged: Boolean = false,
)

/** Shared across the logged-out flow; drives loading/error for every auth action. */
class AuthViewModel(
    private val repo: AuthRepository,
    private val social: SocialSignIn,
    private val config: AppConfigRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(AuthUiState())
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    val appleAvailable: Boolean get() = social.appleSupported

    init {
        // The widget is invisible and its badge is hidden, so the signup screen carries the
        // attribution instead - but only once we know a challenge is configured at all.
        viewModelScope.launch {
            if (config.get().captchaSiteKey.isNotBlank()) {
                _ui.update { it.copy(captchaActive = true) }
            }
        }
    }

    fun clearError() = _ui.update { it.copy(error = null) }
    fun clearNotice() = _ui.update { it.copy(notice = null) }

    fun login(identifier: String, password: String) = run {
        try {
            repo.login(identifier.trim(), password)
        } catch (e: ApiException) {
            // 428: this account has had several failed logins, so each attempt needs a solved
            // challenge. One per tap; a second 428 (a rejected solve) is shown as an error.
            val siteKey = config.get().captchaSiteKey
            if (e.status != 428 || siteKey.isBlank()) throw e
            _ui.update { it.copy(loginChallenged = true) }
            val token = when (val r = solveCaptcha(siteKey)) {
                is CaptchaResult.Success -> r.token
                CaptchaResult.Cancelled -> return@run
                is CaptchaResult.Failed -> throw CaptchaFailure(r.message)
            }
            repo.login(identifier.trim(), password, token)
        }
    }

    fun signup(
        email: String,
        username: String,
        password: String,
        passwordConfirm: String,
        displayName: String?,
        onPending: (email: String) -> Unit,
    ) = run {
        val cleanEmail = email.trim().lowercase()

        // The challenge runs before the request, not on the server's rejection: a signup
        // flood rotates both the email and the IP, so this is the only thing an attacker
        // can't cycle. A blank site key means the server has no secret and won't check.
        val siteKey = config.get().captchaSiteKey
        val token = if (siteKey.isBlank()) null else when (val r = solveCaptcha(siteKey)) {
            is CaptchaResult.Success -> r.token
            // Dismissing the challenge is a choice, not an error - leave the form as it was.
            CaptchaResult.Cancelled -> return@run
            is CaptchaResult.Failed -> throw CaptchaFailure(r.message)
        }

        repo.signup(
            SignupRequest(
                email = cleanEmail,
                username = username.trim(),
                password = password,
                passwordConfirm = passwordConfirm,
                displayName = displayName?.trim()?.ifBlank { null },
                captchaToken = token,
            )
        )
        onPending(cleanEmail)
    }

    fun verifyEmail(email: String, code: String) = run {
        repo.verifyEmail(email, code.trim())
    }

    fun resendCode(email: String, notice: String = "Code sent.") = run {
        repo.resendCode(email)
        _ui.update { it.copy(notice = notice) }
    }

    /** Native Google/Apple flow: get the provider token, then exchange it for a session. */
    fun continueWith(provider: SocialProvider) = run {
        when (val outcome = social.signIn(provider)) {
            is SocialSignInResult.Success -> {
                val cred = outcome.credential
                when (provider) {
                    SocialProvider.GOOGLE -> repo.signInWithGoogle(cred.idToken, cred.displayName, cred.nonce)
                    SocialProvider.APPLE -> repo.signInWithApple(cred.idToken, cred.displayName, cred.nonce, cred.authorizationCode)
                }
            }
            SocialSignInResult.Cancelled -> Unit // user backed out; no error
            is SocialSignInResult.Failure -> _ui.update { it.copy(error = outcome.message) }
        }
    }

    fun forgotPassword(email: String, onSent: (email: String) -> Unit) = run {
        val clean = email.trim().lowercase()
        repo.forgotPassword(clean)
        onSent(clean)
    }

    fun resetPassword(
        email: String,
        code: String,
        password: String,
        passwordConfirm: String,
        onDone: () -> Unit,
    ) = run {
        repo.resetPassword(email, code.trim(), password, passwordConfirm)
        onDone()
    }

    /** Runs [block], tracking loading + mapping failures to a friendly message. */
    private inline fun run(crossinline block: suspend () -> Unit) {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                _ui.update { it.copy(loading = false) }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = friendly(e)) }
            } catch (e: CaptchaFailure) {
                // Not a network problem; saying so would send the user to check their wifi.
                _ui.update {
                    it.copy(loading = false, error = e.message ?: "The challenge failed. Please try again.")
                }
            } catch (e: Throwable) {
                _ui.update { it.copy(loading = false, error = "Couldn't reach the server. Check your connection.") }
            }
        }
    }

    private fun friendly(e: ApiException): String {
        if (e.status == 429 && e.retryAfterSeconds != null) {
            return "Too many attempts. Try again in ${e.retryAfterSeconds}s."
        }
        return e.message
    }
}
