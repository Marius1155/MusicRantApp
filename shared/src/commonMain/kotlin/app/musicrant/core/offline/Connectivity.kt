package app.musicrant.core.offline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.musicrant.core.network.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

/**
 * Whether the app can reach the API right now (audit D18). Offline = the phone reports no
 * network, or it has one but our requests fail at the network level (a dead Wi-Fi, a captive
 * portal, the API down). Any answer from the server, even an error, counts as reachable.
 */
object Connectivity {
    private var deviceOnline = true
    private var serverReachable = true

    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    /** Fires once each time the app gets back online: screens showing saved data reload. */
    private val _reconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val reconnected: SharedFlow<Unit> = _reconnected.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var probe: Job? = null
    private var client: HttpClient? = null

    /** Called once at app start: watches the phone's network and probes the API while offline. */
    fun start(apiClient: HttpClient) {
        if (client != null) return
        client = apiClient
        startNetworkMonitor { online ->
            deviceOnline = online
            update()
            if (online && !serverReachable) probeNow()
        }
    }

    /** "Try again" on the startup screen: check now instead of at the next backoff step. */
    fun retryNow() {
        if (!serverReachable) probe?.cancel()
        if (!serverReachable) probeNow() else _reconnected.tryEmit(Unit)
    }

    fun markReachable() {
        if (serverReachable) return
        serverReachable = true
        update()
    }

    fun markUnreachable() {
        if (!serverReachable) return
        serverReachable = false
        update()
        probeNow()
    }

    /** A request failed: was it the network (as opposed to the server answering with an error)? */
    fun isNetworkFailure(e: Throwable): Boolean =
        e !is CancellationException && e !is ApiException && e !is ResponseException && e !is SerializationException

    private fun update() {
        val was = _offline.value
        val now = !deviceOnline || !serverReachable
        _offline.value = now
        if (was && !now) _reconnected.tryEmit(Unit)
    }

    /** While the API is unreachable, ask /health every few seconds (backing off to 30s). */
    private fun probeNow() {
        val c = client ?: return
        if (probe?.isActive == true) return
        probe = scope.launch {
            var wait = 3_000L
            while (!serverReachable) {
                if (deviceOnline) {
                    runCatching { c.get("/health") }  // success marks reachable via the validator
                }
                if (serverReachable) break
                delay(wait)
                wait = (wait * 2).coerceAtMost(30_000L)
            }
        }
    }
}

/** The phone's own network status; [onChange] gets true when there's a usable network. */
expect fun startNetworkMonitor(onChange: (Boolean) -> Unit)

/** Re-run [reload] each time the app comes back online (a screen showing saved data, or an error). */
fun ViewModel.reloadOnReconnect(reload: () -> Unit) {
    viewModelScope.launch { Connectivity.reconnected.collect { reload() } }
}

/** The message for a request that never reached the server. */
fun networkMessage(fallback: String = "Couldn't reach the server."): String =
    if (Connectivity.offline.value) OFFLINE_MESSAGE else fallback

const val OFFLINE_MESSAGE = "You're offline. This will load when you're back online."
