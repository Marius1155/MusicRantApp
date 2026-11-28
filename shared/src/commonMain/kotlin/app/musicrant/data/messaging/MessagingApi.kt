package app.musicrant.data.messaging

import app.musicrant.core.offline.OfflineCache
import app.musicrant.data.media.ConfirmUploadRequest
import app.musicrant.data.media.UploadRequest
import app.musicrant.data.media.UploadTicket
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody

class MessagingApi(private val client: HttpClient) {

    suspend fun conversations(cursor: String? = null, limit: Int = 20): ConversationsResponse =
        client.get("/conversations") { cursor?.let { parameter("cursor", it) }; parameter("limit", limit) }.body()

    suspend fun requests(cursor: String? = null, limit: Int = 20): ConversationsResponse =
        client.get("/conversations/requests") { cursor?.let { parameter("cursor", it) }; parameter("limit", limit) }.body()

    suspend fun startDm(userId: Long): ConversationDetail =
        client.post("/conversations/dm") { setBody(StartDMRequest(userId)) }.body()

    suspend fun createGroup(name: String, memberIds: List<Long>): ConversationDetail =
        client.post("/conversations/group") { setBody(CreateGroupRequest(name, memberIds)) }.body()

    suspend fun conversation(id: Long): ConversationDetail = client.get("/conversations/$id").body()

    suspend fun accept(id: Long) { client.post("/conversations/$id/accept") }
    suspend fun decline(id: Long) { client.post("/conversations/$id/decline") }
    /** [minutes] null = until unmuted. */
    suspend fun mute(id: Long, minutes: Int? = null) { client.put("/conversations/$id/mute") { setBody(MuteRequest(minutes)) } }

    suspend fun media(convId: Long, cursor: Long? = null, limit: Int = 30): MessageHistoryResponse =
        client.get("/conversations/$convId/media") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()

    suspend fun links(convId: Long, cursor: Long? = null, limit: Int = 30): LinksResponse =
        client.get("/conversations/$convId/links") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()

    suspend fun pictureUploadUrl(id: Long, req: UploadRequest): UploadTicket =
        client.post("/conversations/$id/picture/upload-url") { setBody(req) }.body()

    suspend fun setPicture(id: Long, req: ConfirmUploadRequest): ConversationDetail =
        client.put("/conversations/$id/picture") { setBody(req) }.body()

    suspend fun deletePicture(id: Long): ConversationDetail =
        client.delete("/conversations/$id/picture").body()
    suspend fun unmute(id: Long) { client.delete("/conversations/$id/mute") }

    /** Delete for you; a group is also left. */
    suspend fun deleteConversation(id: Long) { client.delete("/conversations/$id") }

    suspend fun messages(convId: Long, cursor: Long? = null, limit: Int = 30): MessageHistoryResponse =
        client.get("/conversations/$convId/messages") {
            cursor?.let { parameter("cursor", it) }; parameter("limit", limit)
        }.body()

    suspend fun send(convId: Long, body: SendMessageRequest): MessageResponse =
        client.post("/conversations/$convId/messages") { setBody(body) }.body()

    suspend fun uploadUrl(convId: Long, req: MediaUploadRequest): MessageUploadResponse =
        client.post("/conversations/$convId/messages/upload-url") { setBody(req) }.body()

    suspend fun viewMedia(messageId: Long): ViewMediaResponse =
        client.post("/messages/$messageId/view").body()

    suspend fun forwardMany(req: ForwardManyRequest): ShareResponse =
        client.post("/messages/forward") { setBody(req) }.body()

    suspend fun forward(messageId: Long, req: ForwardRequest): ShareResponse =
        client.post("/messages/$messageId/forward") { setBody(req) }.body()

    suspend fun share(req: ShareRequest): ShareResponse =
        client.post("/share") { setBody(req) }.body()

    suspend fun edit(messageId: Long, text: String): MessageResponse =
        client.patch("/messages/$messageId") { setBody(EditMessageRequest(text)) }.body()

    suspend fun delete(messageId: Long) { client.delete("/messages/$messageId") }

    suspend fun react(messageId: Long, emoji: String) {
        client.put("/messages/$messageId/reaction") { setBody(ReactionRequest(emoji)) }
    }

    suspend fun unreact(messageId: Long) { client.delete("/messages/$messageId/reaction") }

    suspend fun markRead(convId: Long, upToMessageId: Long) {
        client.post("/conversations/$convId/read") { setBody(MarkReadRequest(upToMessageId)) }
    }

    // Group management
    suspend fun addMembers(convId: Long, userIds: List<Long>): ConversationDetail =
        client.post("/conversations/$convId/members") { setBody(AddMembersRequest(userIds)) }.body()

    suspend fun removeMember(convId: Long, userId: Long) { client.delete("/conversations/$convId/members/$userId") }

    suspend fun promoteAdmin(convId: Long, userId: Long) { client.post("/conversations/$convId/members/$userId/admin") }

    suspend fun demoteAdmin(convId: Long, userId: Long) { client.delete("/conversations/$convId/members/$userId/admin") }

    suspend fun updateGroup(convId: Long, name: String): ConversationDetail =
        client.patch("/conversations/$convId") { setBody(UpdateGroupRequest(name)) }.body()
}

class MessagingRepository(private val api: MessagingApi, private val cache: OfflineCache) {
    suspend fun conversations(cursor: String? = null): ConversationsResponse =
        if (cursor == null) cache.load("inbox", ConversationsResponse.serializer()) { api.conversations(null) }
        else api.conversations(cursor)
    suspend fun requests(cursor: String? = null) = api.requests(cursor)
    suspend fun startDm(userId: Long) = api.startDm(userId)
    suspend fun createGroup(name: String, memberIds: List<Long>) = api.createGroup(name, memberIds)
    suspend fun conversation(id: Long) = api.conversation(id)
    suspend fun accept(id: Long) = api.accept(id)
    suspend fun decline(id: Long) = api.decline(id)
    suspend fun mute(id: Long, minutes: Int? = null) = api.mute(id, minutes)
    suspend fun media(convId: Long, cursor: Long? = null) = api.media(convId, cursor)
    suspend fun links(convId: Long, cursor: Long? = null) = api.links(convId, cursor)
    suspend fun pictureUploadUrl(id: Long, req: UploadRequest) = api.pictureUploadUrl(id, req)
    suspend fun setPicture(id: Long, req: ConfirmUploadRequest) = api.setPicture(id, req)
    suspend fun deletePicture(id: Long) = api.deletePicture(id)
    suspend fun unmute(id: Long) = api.unmute(id)
    suspend fun deleteConversation(id: Long) = api.deleteConversation(id)
    suspend fun messages(convId: Long, cursor: Long? = null): MessageHistoryResponse =
        if (cursor == null) cache.load("chat-$convId", MessageHistoryResponse.serializer()) { api.messages(convId, null) }
        else api.messages(convId, cursor)
    suspend fun send(convId: Long, body: SendMessageRequest) = api.send(convId, body)
    suspend fun viewMedia(messageId: Long) = api.viewMedia(messageId)
    suspend fun uploadUrl(convId: Long, req: MediaUploadRequest) = api.uploadUrl(convId, req)
    suspend fun forward(messageId: Long, req: ForwardRequest) = api.forward(messageId, req)
    suspend fun forwardMany(messageIds: List<Long>, conversationIds: List<Long>, note: String?) =
        api.forwardMany(ForwardManyRequest(messageIds, conversationIds, note))
    suspend fun share(req: ShareRequest) = api.share(req)
    suspend fun edit(messageId: Long, text: String) = api.edit(messageId, text)
    suspend fun delete(messageId: Long) = api.delete(messageId)
    suspend fun react(messageId: Long, emoji: String) = api.react(messageId, emoji)
    suspend fun unreact(messageId: Long) = api.unreact(messageId)
    suspend fun markRead(convId: Long, upToMessageId: Long) = api.markRead(convId, upToMessageId)
    suspend fun addMembers(convId: Long, userIds: List<Long>) = api.addMembers(convId, userIds)
    suspend fun removeMember(convId: Long, userId: Long) = api.removeMember(convId, userId)
    suspend fun promoteAdmin(convId: Long, userId: Long) = api.promoteAdmin(convId, userId)
    suspend fun demoteAdmin(convId: Long, userId: Long) = api.demoteAdmin(convId, userId)
    suspend fun updateGroup(convId: Long, name: String) = api.updateGroup(convId, name)
}
