# Native Google / Apple sign-in — setup

The code is built and compiles on both platforms. To make it actually run you need to
paste your OAuth client IDs and complete the per-platform store config below.

## 0. Create THREE Google OAuth clients (this is the confusing part)

In Google Cloud → APIs & Services → Credentials, you need **all three**:

| OAuth client type | Why | Used where |
| --- | --- | --- |
| **Web application** | Android's Credential Manager requires a `serverClientId`, which Google defines as a *Web* client ID. The token Android returns is minted for this client (its `aud`). | `GOOGLE_SERVER_CLIENT_ID` (Kotlin) + `serverClientID` (Swift); backend allow-list |
| **iOS** (you have it) | GoogleSignIn on iOS mints tokens with this as `aud`. | `iosClientID` (Swift); backend allow-list |
| **Android** | A registration only: authorizes an app with package `app.musicrant` + your SHA-1 to do Google sign-in. **Its ID is used nowhere** — not in code, not in the backend list. Without it the Android flow fails. | (package + SHA-1 only) |

So yes — you do need an Android client, but you never paste its ID anywhere. The Web
client is what both platforms reference and what the backend trusts on Android.

## 1. Client IDs to paste

| Where | Constant | Value |
| --- | --- | --- |
| `shared/.../core/social/SocialAuthConfig.kt` | `GOOGLE_SERVER_CLIENT_ID` | Google **Web** OAuth client ID |
| `iosApp/iosApp/SocialSignInBridge.swift` | `GoogleConfig.iosClientID` | Google **iOS** OAuth client ID |
| `iosApp/iosApp/SocialSignInBridge.swift` | `GoogleConfig.serverClientID` | Google **Web** OAuth client ID (same as above) |

**Backend `GOOGLE_CLIENT_IDS` must contain:** the **Web** client ID (Android logins) and
the **iOS** client ID (iOS logins). The Android client ID is NOT needed here (Android
tokens carry the Web client's `aud`). Also add the iOS bundle id (`app.musicrant`) to
`APPLE_CLIENT_IDS`. The API verifies each token's `aud` against these lists.

## 2. Android (Google via Credential Manager)

- Create the **Android** OAuth client (section 0) with package `app.musicrant` and your
  **SHA-1 fingerprint** (debug AND release keystores — they differ). No Android client ID
  goes in code; Credential Manager uses the Web client ID as `serverClientId`.
- Requires Google Play services on the device/emulator (use a Google-APIs emulator image).
- No manifest changes needed; `INTERNET` is already declared.

## 3. iOS (Google SDK + Apple capability)

**a) Add the GoogleSignIn package** (Xcode → File → Add Package Dependencies):
`https://github.com/google/GoogleSignIn-iOS` → add the `GoogleSignIn` product to the
`iosApp` target.

**b) Add the URL scheme** for Google's callback. In `iosApp` target → Info → URL Types,
add a scheme equal to your iOS client ID **reversed**, i.e.
`com.googleusercontent.apps.REVERSED_IOS_CLIENT_ID`. (`onOpenURL` already forwards it to
`GIDSignIn.sharedInstance.handle` in `iOSApp.swift`.)

**c) Enable "Sign in with Apple"**: `iosApp` target → Signing & Capabilities →
**+ Capability** → Sign in with Apple. (Native Apple needs no SDK — it's
AuthenticationServices, already imported.)

## How it's wired (for reference)

- Common `SocialSignIn` interface (`core/social/`) → `AuthViewModel.continueWith(provider)`
  → `AuthRepository.signInWith{Google,Apple}` → `POST /auth/google|/auth/apple` with the
  provider `id_token` (+ Apple's first-time `display_name`).
- Android: `AndroidSocialSignIn` (Credential Manager + `GoogleIdTokenCredential`); Apple
  hidden (`appleSupported = false`). The current Activity is tracked by `ActivityProvider`.
- iOS: Kotlin `SocialSignInBridge` interface implemented in Swift `IosSocialBridge`
  (GoogleSignIn + ASAuthorizationController), injected via
  `KoinIosKt.doInitKoinIos(socialBridge:)`.
