package app.musicrant.core.social

/**
 * OAuth client identifiers for native social sign-in.
 *
 * The value below must also appear in the backend's GOOGLE_CLIENT_IDS allow-list,
 * since the backend verifies the ID token's `aud` against it.
 */
object SocialAuthConfig {
    // Google Cloud OAuth 2.0 "Web application" client ID.
    // Android Credential Manager uses it as the serverClientId, so the issued
    // token's audience is this web client. PASTE the real value.
    const val GOOGLE_SERVER_CLIENT_ID = "524459737130-fj5pqj9mba3tbg37st2s24k0vgc37dm4.apps.googleusercontent.com"
}
