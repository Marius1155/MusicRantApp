package app.musicrant.core.storage

import com.russhwolf.settings.Settings
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Persists auth tokens and a stable per-install device id. Backed by the
 * platform secure store (Keychain on iOS, EncryptedSharedPreferences on Android).
 */
class TokenStore(private val settings: Settings) {

    val accessToken: String?
        get() = settings.getStringOrNull(KEY_ACCESS)

    val refreshToken: String?
        get() = settings.getStringOrNull(KEY_REFRESH)

    val isLoggedIn: Boolean
        get() = refreshToken != null

    fun saveTokens(access: String, refresh: String) {
        settings.putString(KEY_ACCESS, access)
        settings.putString(KEY_REFRESH, refresh)
    }

    fun updateAccessToken(access: String) {
        settings.putString(KEY_ACCESS, access)
    }

    /** Set right after a fresh signup so the app shows the cold-start rating flow before the
     * home feed; survives a relaunch mid-onboarding and is cleared once done or skipped. */
    var onboardingPending: Boolean
        get() = settings.getBoolean(KEY_ONBOARDING, false)
        set(value) = settings.putBoolean(KEY_ONBOARDING, value)

    /** Set after a social signup so the app first asks for a username + display name (social
     * accounts start with an auto-generated handle); cleared once chosen. */
    var profileSetupPending: Boolean
        get() = settings.getBoolean(KEY_PROFILE_SETUP, false)
        set(value) = settings.putBoolean(KEY_PROFILE_SETUP, value)

    fun clear() {
        settings.remove(KEY_ACCESS)
        settings.remove(KEY_REFRESH)
        settings.remove(KEY_ONBOARDING)
        settings.remove(KEY_PROFILE_SETUP)
    }

    /** Stable id generated once per install and reused for every login/refresh. */
    @OptIn(ExperimentalUuidApi::class)
    fun deviceId(): String {
        settings.getStringOrNull(KEY_DEVICE_ID)?.let { return it }
        val id = Uuid.random().toString()
        settings.putString(KEY_DEVICE_ID, id)
        return id
    }

    private companion object {
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_ONBOARDING = "onboarding_pending"
        const val KEY_PROFILE_SETUP = "profile_setup_pending"
    }
}
