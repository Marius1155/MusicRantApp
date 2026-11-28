package app.musicrant.core.push

import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.auth.AuthState
import app.musicrant.data.push.PushApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the server's copy of this device's push token current.
 *
 * The token (from FCM on Android, APNs/FCM on iOS) can arrive before or after login, and it
 * rotates independently of the session. We cache the newest token plus whatever we last
 * uploaded, and (re)push to the server whenever we hold both a token and a logged-in session.
 * The server drops the device row on logout, so we forget what we uploaded then and re-send on
 * the next login.
 */
class PushController(
    private val api: PushApi,
    authRepo: AuthRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var latestToken: String? = null
    private var uploadedToken: String? = null
    private var loggedIn = false

    init {
        scope.launch {
            authRepo.state.collect { state ->
                val nowLoggedIn = state is AuthState.LoggedIn
                mutex.withLock {
                    if (!nowLoggedIn) uploadedToken = null
                    loggedIn = nowLoggedIn
                }
                sync()
            }
        }
    }

    /** The newest token we hold, for requests that recreate this device's session row. */
    fun currentToken(): String? = latestToken

    /** Called by platform code when FCM/APNs hands us a (new) registration token. */
    fun onToken(token: String) {
        scope.launch {
            mutex.withLock { latestToken = token }
            sync()
        }
    }

    private suspend fun sync() {
        val token = mutex.withLock {
            val t = latestToken
            if (!loggedIn || t == null || t == uploadedToken) return
            t
        }
        runCatching { api.updateToken(token) }
            .onSuccess { mutex.withLock { uploadedToken = token } }
    }
}
