package app.musicrant.core.social

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Implemented in Swift (iosApp). Uses native AuthenticationServices for Apple and
 * the GoogleSignIn SDK for Google, then reports back through these callbacks.
 */
interface SocialSignInBridge {
    fun signIn(
        provider: String, // "google" | "apple"
        // nonce: the raw one-time value (its SHA-256 went to the provider); code: Apple only
        onSuccess: (idToken: String, displayName: String?, nonce: String?, authorizationCode: String?) -> Unit,
        onCancel: () -> Unit,
        onError: (message: String) -> Unit,
    )
}

/** Adapts the callback-based Swift bridge to the common suspend API. */
class IosSocialSignIn(private val bridge: SocialSignInBridge) : SocialSignIn {

    override val appleSupported: Boolean = true

    override suspend fun signIn(provider: SocialProvider): SocialSignInResult =
        suspendCancellableCoroutine { cont ->
            bridge.signIn(
                provider = provider.name.lowercase(),
                onSuccess = { idToken, displayName, nonce, code ->
                    if (cont.isActive) {
                        cont.resume(SocialSignInResult.Success(SocialCredential(idToken, displayName, nonce, code)))
                    }
                },
                onCancel = { if (cont.isActive) cont.resume(SocialSignInResult.Cancelled) },
                onError = { message -> if (cont.isActive) cont.resume(SocialSignInResult.Failure(message)) },
            )
        }
}
