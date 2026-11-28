package app.musicrant.core.social

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import app.musicrant.core.platform.ActivityProvider
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** Google via Credential Manager. Apple is unsupported on Android for now. */
class AndroidSocialSignIn(private val appContext: Context) : SocialSignIn {

    override val appleSupported: Boolean = false

    override suspend fun signIn(provider: SocialProvider): SocialSignInResult = when (provider) {
        SocialProvider.GOOGLE -> google()
        SocialProvider.APPLE -> SocialSignInResult.Failure("Apple sign-in isn't available on Android.")
    }

    private suspend fun google(): SocialSignInResult {
        val activity = ActivityProvider.current
            ?: return SocialSignInResult.Failure("No active screen to show the Google prompt.")

        // One-time nonce (D11): Google copies its hash into the token; the server gets the raw value.
        val nonce = newNonce()
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(SocialAuthConfig.GOOGLE_SERVER_CLIENT_ID)
            .setNonce(sha256Hex(nonce))
            .setFilterByAuthorizedAccounts(false) // show all accounts, not just previously used
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        return try {
            val response = CredentialManager.create(appContext).getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                SocialSignInResult.Success(
                    SocialCredential(idToken = google.idToken, displayName = google.displayName, nonce = nonce)
                )
            } else {
                SocialSignInResult.Failure("Unexpected Google credential type.")
            }
        } catch (e: GetCredentialCancellationException) {
            SocialSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            SocialSignInResult.Failure("No Google account found on this device.")
        } catch (e: GoogleIdTokenParsingException) {
            SocialSignInResult.Failure("Couldn't read the Google token.")
        } catch (e: GetCredentialException) {
            SocialSignInResult.Failure(e.message ?: "Google sign-in failed.")
        }
    }
}

private fun newNonce(): String {
    val bytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
    return android.util.Base64.encodeToString(bytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
}

private fun sha256Hex(value: String): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
