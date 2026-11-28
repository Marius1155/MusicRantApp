package app.musicrant.data.auth

import app.musicrant.core.platform.platformInfo
import app.musicrant.core.storage.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody

/** Thin wrapper over the backend auth and account endpoints. */
class AuthApi(
    private val client: HttpClient,
    private val tokenStore: TokenStore,
) {
    private fun device(fcmToken: String? = null): DeviceInfo {
        val info = platformInfo()
        return DeviceInfo(
            deviceId = tokenStore.deviceId(),
            platform = info.os,
            deviceName = info.deviceName,
            fcmToken = fcmToken,
        )
    }

    suspend fun signup(req: SignupRequest): SignupPendingResponse =
        client.post("/auth/signup") { setBody(req) }.body()

    suspend fun verifyEmail(email: String, code: String): TokenResponse =
        client.post("/auth/verify-email") {
            setBody(VerifyEmailRequest(email = email, code = code, device = device()))
        }.body()

    suspend fun resendCode(email: String) {
        client.post("/auth/resend-code") { setBody(ResendCodeRequest(email)) }
    }

    suspend fun login(identifier: String, password: String, captchaToken: String? = null): TokenResponse =
        client.post("/auth/login") {
            setBody(LoginRequest(identifier, password, device(), captchaToken))
        }.body()

    suspend fun google(idToken: String, displayName: String? = null, nonce: String? = null): TokenResponse =
        client.post("/auth/google") {
            setBody(SocialAuthRequest(idToken, null, displayName, device(), nonce))
        }.body()

    suspend fun apple(
        idToken: String, displayName: String? = null, nonce: String? = null, authorizationCode: String? = null,
    ): TokenResponse =
        client.post("/auth/apple") {
            setBody(SocialAuthRequest(idToken, null, displayName, device(), nonce, authorizationCode))
        }.body()

    suspend fun forgotPassword(email: String) {
        client.post("/auth/forgot-password") { setBody(ForgotPasswordRequest(email)) }
    }

    suspend fun resetPassword(email: String, code: String, password: String, passwordConfirm: String) {
        client.post("/auth/reset-password") {
            setBody(ResetPasswordRequest(email, code, password, passwordConfirm))
        }
    }

    suspend fun checkUsername(username: String): Boolean =
        client.get("/auth/check-username") { parameter("username", username) }
            .body<AvailabilityResponse>().available

    suspend fun checkEmail(email: String): Boolean =
        client.get("/auth/check-email") { parameter("email", email) }
            .body<AvailabilityResponse>().available

    suspend fun logout(refreshToken: String) {
        client.post("/auth/logout") { setBody(LogoutRequest(refreshToken)) }
    }

    suspend fun me(): UserResponse =
        client.get("/auth/me").body()
}
