package app.musicrant.data.messaging

import app.musicrant.core.AppConfig
import app.musicrant.core.network.appJson
import app.musicrant.core.storage.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** A realtime event pushed by the server over the WebSocket. */
sealed interface WsEvent {
    data class NewMessage(val conversationId: Long, val message: MessageResponse) : WsEvent
    data class EditedMessage(val conversationId: Long, val message: MessageResponse) : WsEvent
    data class DeletedMessage(val conversationId: Long, val messageId: Long) : WsEvent
    data class Reaction(val conversationId: Long, val messageId: Long, val userId: Long, val emoji: String?) : WsEvent
    data class Typing(val conversationId: Long, val userId: Long, val isTyping: Boolean) : WsEvent
    data class Read(
        val conversationId: Long, val userId: Long,
        val lastReadMessageId: Long?, val lastDeliveredMessageId: Long?,
    ) : WsEvent
    data class ConversationChanged(val conversationId: Long) : WsEvent
    /** A like/reply/repost/follow/mention while the app is open (drives the in-app banner). */
    data class Notification(
        val kind: String,
        val text: String,
        val targetReviewId: Long?,
        val actorId: Long?,
        val actorName: String,
        val actorPicture: String?,
    ) : WsEvent
}

/**
 * Single long-lived WebSocket to `/ws`. Receives all realtime events as [events]; outbound
 * frames (typing/read/delivered/focus) go through the helper methods. Auto-reconnects.
 * Message *sending* uses the REST endpoint (which also fans out over this socket).
 */
class MessagingSocket(
    private val client: HttpClient,
    private val tokens: TokenStore,
) {
    private val wsBase = AppConfig.BASE_URL.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var session: DefaultClientWebSocketSession? = null

    /** Idempotent: opens (and keeps) the connection. Safe to call from any screen. */
    fun ensureStarted() {
        if (loop?.isActive == true) return
        loop = scope.launch { runLoop() }
    }

    /**
     * Close the connection and stop reconnecting. Called when the app goes to the background so
     * the server's presence key expires and it starts sending FCM pushes instead of live frames.
     */
    fun stop() {
        loop?.cancel()
        loop = null
        session = null
    }

    private suspend fun runLoop() {
        var failures = 0
        while (scope.isActive) {
            val token = tokens.accessToken
            if (token == null) { delay(2000); continue }
            var connected = false
            try {
                // Token in the Authorization header, not the URL: URLs land in Cloudflare, ALB
                // and server access logs. No `?token=` fallback, deliberately (D1): if an engine
                // drops handshake headers, the socket must fail visibly rather than leak.
                client.webSocket(
                    urlString = "$wsBase/ws",
                    request = { header(HttpHeaders.Authorization, "Bearer $token") },
                ) {
                    connected = true
                    session = this
                    val pinger = launch {
                        while (isActive) {
                            delay(15_000)
                            runCatching { send(Frame.Text(frame("ping"))) }
                        }
                    }
                    try {
                        for (frame in incoming) {
                            if (frame is Frame.Text) handle(frame.readText())
                        }
                    } finally {
                        pinger.cancel()
                    }
                }
            } catch (_: Throwable) {
                // network blip / token expiry; fall through to reconnect
            }
            session = null
            // The socket's access JWT isn't auto-refreshed like REST calls are, so a rejected
            // handshake (expired token) would loop forever on the stale token. On a failed
            // connect, poke an authed endpoint so the Auth plugin refreshes + stores a fresh
            // token before we retry.
            if (!connected) {
                runCatching { client.get("${AppConfig.BASE_URL}/auth/me") }
            }
            // Back off with jitter: every client retrying on the same 2s beat during an
            // outage is what keeps a recovering server down.
            failures = if (connected) 0 else (failures + 1).coerceAtMost(4)
            delay((2000L shl failures).coerceAtMost(30_000L) + kotlin.random.Random.nextLong(0, 1000))
        }
    }

    private suspend fun handle(text: String) {
        val obj = runCatching { appJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return
        val cid = obj["conversation_id"]?.jsonPrimitive?.longOrNull
        when (type) {
            "message", "message_edited" -> {
                val msgEl = obj["message"] ?: return
                val msg = runCatching { appJson.decodeFromJsonElement(MessageResponse.serializer(), msgEl) }.getOrNull() ?: return
                _events.emit(
                    if (type == "message") WsEvent.NewMessage(msg.conversationId, msg)
                    else WsEvent.EditedMessage(msg.conversationId, msg)
                )
            }
            "message_deleted" -> {
                val mid = obj["message_id"]?.jsonPrimitive?.longOrNull ?: return
                if (cid != null) _events.emit(WsEvent.DeletedMessage(cid, mid))
            }
            "reaction" -> {
                val mid = obj["message_id"]?.jsonPrimitive?.longOrNull ?: return
                val uid = obj["user_id"]?.jsonPrimitive?.longOrNull ?: return
                if (cid != null) _events.emit(WsEvent.Reaction(cid, mid, uid, obj["emoji"]?.jsonPrimitive?.contentOrNull))
            }
            "typing" -> {
                val uid = obj["user_id"]?.jsonPrimitive?.longOrNull ?: return
                val isTyping = obj["is_typing"]?.jsonPrimitive?.booleanOrNull ?: false
                if (cid != null) _events.emit(WsEvent.Typing(cid, uid, isTyping))
            }
            "read" -> {
                val uid = obj["user_id"]?.jsonPrimitive?.longOrNull ?: return
                if (cid != null) _events.emit(
                    WsEvent.Read(
                        cid, uid,
                        obj["last_read_message_id"]?.jsonPrimitive?.longOrNull,
                        obj["last_delivered_message_id"]?.jsonPrimitive?.longOrNull,
                    )
                )
            }
            "conversation", "conversation_update" -> if (cid != null) _events.emit(WsEvent.ConversationChanged(cid))
            "notification" -> {
                val actor = obj["actor"] as? kotlinx.serialization.json.JsonObject
                _events.emit(
                    WsEvent.Notification(
                        kind = obj["kind"]?.jsonPrimitive?.contentOrNull ?: return,
                        text = obj["text"]?.jsonPrimitive?.contentOrNull ?: return,
                        targetReviewId = obj["target_review_id"]?.jsonPrimitive?.longOrNull,
                        actorId = actor?.get("id")?.jsonPrimitive?.longOrNull,
                        actorName = actor?.get("display_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            ?: actor?.get("username")?.jsonPrimitive?.contentOrNull ?: "",
                        actorPicture = actor?.get("profile_picture")?.jsonPrimitive?.contentOrNull,
                    ),
                )
            }
        }
    }

    // Outbound helpers (best-effort; silently dropped if not connected)

    fun typing(conversationId: Long, isTyping: Boolean) = fire {
        frame("typing") { put("conversation_id", conversationId); put("is_typing", isTyping) }
    }

    fun markRead(conversationId: Long, upToMessageId: Long) = fire {
        frame("read") { put("conversation_id", conversationId); put("up_to_message_id", upToMessageId) }
    }

    fun markDelivered(conversationId: Long, upToMessageId: Long) = fire {
        frame("delivered") { put("conversation_id", conversationId); put("up_to_message_id", upToMessageId) }
    }

    fun focus(focus: String) = fire { frame("focus") { put("focus", focus) } }

    private fun fire(build: () -> String) {
        scope.launch { runCatching { session?.send(Frame.Text(build())) } }
    }

    private fun frame(type: String, extra: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null): String {
        val obj: JsonObject = buildJsonObject {
            put("type", type)
            extra?.invoke(this)
        }
        return obj.toString()
    }
}
