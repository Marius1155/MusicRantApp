package app.musicrant.data.push

import app.musicrant.core.storage.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FcmTokenRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("fcm_token") val fcmToken: String,
)

/** Registers this device's push token against the current account. */
class PushApi(
    private val client: HttpClient,
    private val tokenStore: TokenStore,
) {
    suspend fun updateToken(fcmToken: String) {
        client.put("/users/me/fcm-token") {
            setBody(FcmTokenRequest(deviceId = tokenStore.deviceId(), fcmToken = fcmToken))
        }
    }
}
