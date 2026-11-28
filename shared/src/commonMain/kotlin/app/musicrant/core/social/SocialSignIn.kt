package app.musicrant.core.social

enum class SocialProvider { GOOGLE, APPLE }

/** What a provider hands back: the id_token we POST to /auth/{google,apple}. */
data class SocialCredential(
    val idToken: String,
    /** Apple returns the name only on the first authorization; null otherwise. */
    val displayName: String? = null,
    /**
     * The raw one-time value this sign-in was started with. Its SHA-256 went to Google/Apple,
     * who put it in the token; the server checks the pair and accepts each nonce once, so a
     * copied token can't be replayed (audit D11).
     */
    val nonce: String? = null,
    /** Apple only: the one-time code the server trades for a token it can revoke on deletion. */
    val authorizationCode: String? = null,
)

sealed interface SocialSignInResult {
    data class Success(val credential: SocialCredential) : SocialSignInResult
    data object Cancelled : SocialSignInResult
    data class Failure(val message: String) : SocialSignInResult
}

/** Platform-backed native sign-in. Apple is iOS-only for now. */
interface SocialSignIn {
    val appleSupported: Boolean
    suspend fun signIn(provider: SocialProvider): SocialSignInResult
}
