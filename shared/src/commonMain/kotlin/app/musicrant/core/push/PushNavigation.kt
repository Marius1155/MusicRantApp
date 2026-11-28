package app.musicrant.core.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a tapped push should take the user. */
sealed interface PushTarget {
    data class Conversation(val id: Long) : PushTarget
    data object Activity : PushTarget
}

/**
 * Bridges a tapped notification (delivered by the platform) to in-app navigation. Platform code
 * calls [handle] with the FCM data payload; MainScreen observes [pending] and routes: message
 * pushes open the conversation, everything else (post/profile interactions) opens Activity.
 */
object PushNavigation {
    private val _pending = MutableStateFlow<PushTarget?>(null)
    val pending: StateFlow<PushTarget?> = _pending.asStateFlow()

    fun handle(data: Map<String, String>) {
        val type = data["type"] ?: return
        _pending.value = if (type == "message") {
            data["conversation_id"]?.toLongOrNull()?.let { PushTarget.Conversation(it) } ?: PushTarget.Activity
        } else {
            PushTarget.Activity
        }
    }

    fun consume() { _pending.value = null }
}
