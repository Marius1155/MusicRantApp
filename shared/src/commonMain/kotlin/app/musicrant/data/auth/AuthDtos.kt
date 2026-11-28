package app.musicrant.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Mirrors app/schemas/auth.py on the backend.

@Serializable
data class DeviceInfo(
    @SerialName("device_id") val deviceId: String? = null,
    val platform: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
    @SerialName("fcm_token") val fcmToken: String? = null,
)

@Serializable
data class SignupRequest(
    val email: String,
    val username: String,
    val password: String,
    @SerialName("password_confirm") val passwordConfirm: String,
    @SerialName("display_name") val displayName: String? = null,
    /** hCaptcha solve; omitted when the server hasn't configured a challenge. */
    @SerialName("captcha_token") val captchaToken: String? = null,
)

@Serializable
data class VerifyEmailRequest(
    val email: String,
    val code: String,
    val device: DeviceInfo? = null,
)

@Serializable
data class ResendCodeRequest(val email: String)

@Serializable
data class LoginRequest(
    val identifier: String,
    val password: String,
    val device: DeviceInfo? = null,
    /** Required (428 until sent) once the account has had several failed logins. */
    @SerialName("captcha_token") val captchaToken: String? = null,
)

@Serializable
data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
    val device: DeviceInfo? = null,
)

@Serializable
data class LogoutRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class ForgotPasswordRequest(val email: String)

@Serializable
data class ResetPasswordRequest(
    val email: String,
    val code: String,
    val password: String,
    @SerialName("password_confirm") val passwordConfirm: String,
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    val password: String,
    @SerialName("password_confirm") val passwordConfirm: String,
    val device: DeviceInfo? = null,
)

@Serializable
data class SocialAuthRequest(
    @SerialName("id_token") val idToken: String,
    val username: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val device: DeviceInfo? = null,
    val nonce: String? = null,
    @SerialName("authorization_code") val authorizationCode: String? = null,
)

// Responses

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
    @SerialName("is_new_user") val isNewUser: Boolean = false,
)

@Serializable
data class SignupPendingResponse(
    val message: String,
    val email: String,
    @SerialName("verification_required") val verificationRequired: Boolean = true,
)

@Serializable
data class AvailabilityResponse(val available: Boolean)

@Serializable
data class UserResponse(
    val id: Long,
    val email: String,
    val username: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("is_verified") val isVerified: Boolean,
    @SerialName("subscription_tier") val subscriptionTier: String,
    val role: String = "user",
    @SerialName("created_at") val createdAt: String,
)
