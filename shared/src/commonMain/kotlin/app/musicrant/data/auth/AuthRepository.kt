package app.musicrant.data.auth

import kotlinx.coroutines.flow.first
import app.musicrant.core.offline.OfflineCache
import app.musicrant.core.network.ApiException
import app.musicrant.core.network.clearBearerCache
import app.musicrant.core.storage.TokenStore
import app.musicrant.data.search.SearchHistoryStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Observable session: who is signed in, or nobody. */
sealed interface AuthState {
    data object Loading : AuthState
    data object LoggedOut : AuthState
    data class LoggedIn(
        val user: UserResponse,
        val needsOnboarding: Boolean = false,
        val needsProfileSetup: Boolean = false,
    ) : AuthState
}

/** Owns auth side effects + the session state the UI reacts to. */
class AuthRepository(
    private val api: AuthApi,
    private val tokenStore: TokenStore,
    private val httpClient: HttpClient,
    private val searchHistory: SearchHistoryStore,
    private val cache: OfflineCache,
) {
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Restore session on launch: if we hold a refresh token, fetch the user. */
    suspend fun bootstrap() {
        if (!tokenStore.isLoggedIn) {
            cache.clearAll()  // whatever a past session left must not outlive it
            _state.value = AuthState.LoggedOut
            return
        }
        // Open straight away from the last known account (D18): offline, the app shows what
        // it saved instead of a spinner; the check below confirms or ends the session.
        cache.readSession(UserResponse.serializer())?.let { saved ->
            cache.setUser(saved.id)
            if (_state.value == AuthState.Loading) _state.value = loggedIn(saved)
        }
        // Only the server refusing the session ends it. Offline, a timeout or a 5xx keeps the
        // tokens and tries again, or opening the app in a tunnel would log people out.
        var wait = 1_000L
        while (true) {
            try {
                val user = api.me()
                remember(user)
                _state.value = loggedIn(user)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e.status == 401 || e.status == 403 || e.status == 404) {
                    tokenStore.clear()
                    httpClient.clearBearerCache()
                    cache.clearAll()
                    cache.setUser(null)
                    _state.value = AuthState.LoggedOut
                    return
                }
            } catch (_: Throwable) {
            }
            // Wakes early when the connection comes back (or "Try again" on the splash).
            kotlinx.coroutines.withTimeoutOrNull(wait) { app.musicrant.core.offline.Connectivity.reconnected.first() }
            wait = (wait * 2).coerceAtMost(15_000L)
        }
    }

    /** Re-fetch the current user (e.g. after a tier change) so the app reflects it immediately. */
    suspend fun refreshUser() {
        runCatching { api.me() }.onSuccess { remember(it); _state.value = loggedIn(it) }
    }

    /** Kept so the next start can open from it with no connection. */
    private suspend fun remember(user: UserResponse) {
        cache.setUser(user.id)
        runCatching { cache.saveSession(UserResponse.serializer(), user) }
    }

    private fun loggedIn(user: UserResponse) = AuthState.LoggedIn(
        user,
        needsOnboarding = tokenStore.onboardingPending,
        needsProfileSetup = tokenStore.profileSetupPending,
    )

    /** Social signup only: username + display name chosen, drop the flag and continue. */
    fun finishProfileSetup() {
        tokenStore.profileSetupPending = false
        val s = _state.value
        if (s is AuthState.LoggedIn) _state.value = s.copy(needsProfileSetup = false)
    }

    /** Cold-start rating flow done or skipped: drop the flag and fall through to the home feed. */
    fun finishOnboarding() {
        tokenStore.onboardingPending = false
        val s = _state.value
        if (s is AuthState.LoggedIn) _state.value = s.copy(needsOnboarding = false)
    }

    suspend fun signup(req: SignupRequest): SignupPendingResponse = api.signup(req)

    suspend fun resendCode(email: String) = api.resendCode(email)

    suspend fun verifyEmail(email: String, code: String) {
        val tokens = api.verifyEmail(email, code)
        // Email signup just completed: show the cold-start rating flow before the home feed.
        completeLogin(tokens, isSignup = true)
    }

    suspend fun login(identifier: String, password: String, captchaToken: String? = null) {
        val tokens = api.login(identifier, password, captchaToken)
        completeLogin(tokens)
    }

    suspend fun signInWithGoogle(idToken: String, displayName: String?, nonce: String?) {
        val tokens = api.google(idToken, displayName, nonce)
        completeLogin(tokens, isSignup = tokens.isNewUser, needsProfileSetup = tokens.isNewUser)
    }

    suspend fun signInWithApple(idToken: String, displayName: String?, nonce: String?, authorizationCode: String?) {
        val tokens = api.apple(idToken, displayName, nonce, authorizationCode)
        completeLogin(tokens, isSignup = tokens.isNewUser, needsProfileSetup = tokens.isNewUser)
    }

    suspend fun forgotPassword(email: String) = api.forgotPassword(email)

    suspend fun resetPassword(email: String, code: String, password: String, passwordConfirm: String) =
        api.resetPassword(email, code, password, passwordConfirm)

    suspend fun checkUsername(username: String): Boolean = api.checkUsername(username)

    suspend fun checkEmail(email: String): Boolean = api.checkEmail(email)

    suspend fun logout() {
        tokenStore.refreshToken?.let { runCatching { api.logout(it) } }
        tokenStore.clear()
        // Drop the cached bearer token so a subsequent login doesn't reuse this account's token,
        // and wipe device-local caches so nothing from this account carries into the next.
        httpClient.clearBearerCache()
        searchHistory.clearQueries()
        searchHistory.clearObjects()
        cache.clearAll()  // the saved feed, messages and profiles go with the session (D18)
        cache.setUser(null)
        _state.value = AuthState.LoggedOut
    }

    private suspend fun completeLogin(
        tokens: TokenResponse, isSignup: Boolean = false, needsProfileSetup: Boolean = false,
    ) {
        tokenStore.saveTokens(tokens.accessToken, tokens.refreshToken)
        // Force Ktor to pick up the just-saved tokens instead of a previously cached one.
        httpClient.clearBearerCache()
        if (isSignup) tokenStore.onboardingPending = true
        if (needsProfileSetup) tokenStore.profileSetupPending = true
        val user = api.me()
        cache.clearAll()  // a new login never sees another account's saved screens
        remember(user)
        _state.value = loggedIn(user)
    }
}
