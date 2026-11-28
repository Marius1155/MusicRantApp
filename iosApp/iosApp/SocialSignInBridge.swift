import UIKit
import AuthenticationServices
import CryptoKit
import GoogleSignIn
import Security
import Shared

/// Google Cloud OAuth client IDs. The web (server) client ID must be in the
/// backend's GOOGLE_CLIENT_IDS; the iOS client ID must also be listed there,
/// since native Google tokens carry it as the audience.
private enum GoogleConfig {
    static let iosClientID = "524459737130-dsbl88c0mu0udq9ji07n020oiffueblq.apps.googleusercontent.com"
    static let serverClientID = "524459737130-fj5pqj9mba3tbg37st2s24k0vgc37dm4.apps.googleusercontent.com"
}

/// Implements the Kotlin `SocialSignInBridge` protocol exported from the Shared framework.
final class IosSocialBridge: NSObject, SocialSignInBridge {

    // Held only while an Apple request is in flight (the delegate is async).
    private var onSuccess: ((String, String?, String?, String?) -> Void)?
    private var appleNonce: String?
    private var onCancel: (() -> Void)?
    private var onError: ((String) -> Void)?

    func signIn(
        provider: String,
        onSuccess: @escaping (String, String?, String?, String?) -> Void,
        onCancel: @escaping () -> Void,
        onError: @escaping (String) -> Void
    ) {
        switch provider {
        case "google":
            signInWithGoogle(onSuccess: onSuccess, onCancel: onCancel, onError: onError)
        case "apple":
            signInWithApple(onSuccess: onSuccess, onCancel: onCancel, onError: onError)
        default:
            onError("Unknown provider.")
        }
    }

    // MARK: Google

    private func signInWithGoogle(
        onSuccess: @escaping (String, String?, String?, String?) -> Void,
        onCancel: @escaping () -> Void,
        onError: @escaping (String) -> Void
    ) {
        guard let presenter = Self.topViewController() else {
            onError("No screen to present Google sign-in.")
            return
        }
        let config = GIDConfiguration(clientID: GoogleConfig.iosClientID, serverClientID: GoogleConfig.serverClientID)
        GIDSignIn.sharedInstance.configuration = config
        // One-time nonce (D11): Google copies its hash into the ID token, the server gets the raw value.
        let nonce = Self.newNonce()
        GIDSignIn.sharedInstance.signIn(
            withPresenting: presenter, hint: nil, additionalScopes: nil, nonce: Self.sha256Hex(nonce)
        ) { result, error in
            if let error = error as NSError? {
                if error.code == GIDSignInError.canceled.rawValue {
                    onCancel()
                } else {
                    onError(error.localizedDescription)
                }
                return
            }
            guard let idToken = result?.user.idToken?.tokenString else {
                onError("Google did not return an ID token.")
                return
            }
            onSuccess(idToken, result?.user.profile?.name, nonce, nil)
        }
    }

    // MARK: Apple

    private func signInWithApple(
        onSuccess: @escaping (String, String?, String?, String?) -> Void,
        onCancel: @escaping () -> Void,
        onError: @escaping (String) -> Void
    ) {
        self.onSuccess = onSuccess
        self.onCancel = onCancel
        self.onError = onError

        let nonce = Self.newNonce()
        self.appleNonce = nonce
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        request.nonce = Self.sha256Hex(nonce)
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = self
        controller.presentationContextProvider = self
        controller.performRequests()
    }

    private func clearAppleCallbacks() {
        onSuccess = nil
        onCancel = nil
        onError = nil
        appleNonce = nil
    }

    // MARK: Helpers

    /// 32 random bytes, base64url: the raw nonce the server checks against the token.
    private static func newNonce() -> String {
        var bytes = [UInt8](repeating: 0, count: 32)
        if SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes) != errSecSuccess {
            bytes = (0..<32).map { _ in UInt8.random(in: 0...255) }
        }
        return Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func sha256Hex(_ value: String) -> String {
        SHA256.hash(data: Data(value.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    private static func topViewController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes
            .first { $0.activationState == .foregroundActive } as? UIWindowScene
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }
}

// MARK: Apple delegate

extension IosSocialBridge: ASAuthorizationControllerDelegate {
    func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization authorization: ASAuthorization
    ) {
        defer { clearAppleCallbacks() }
        guard
            let credential = authorization.credential as? ASAuthorizationAppleIDCredential,
            let tokenData = credential.identityToken,
            let idToken = String(data: tokenData, encoding: .utf8)
        else {
            onError?("Apple did not return an identity token.")
            return
        }
        // Apple supplies the name only on the very first authorization.
        let name = [credential.fullName?.givenName, credential.fullName?.familyName]
            .compactMap { $0 }
            .joined(separator: " ")
        // The one-time code lets the server revoke this sign-in when the account is deleted.
        let code = credential.authorizationCode.flatMap { String(data: $0, encoding: .utf8) }
        onSuccess?(idToken, name.isEmpty ? nil : name, appleNonce, code)
    }

    func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithError error: Error
    ) {
        defer { clearAppleCallbacks() }
        if let authError = error as? ASAuthorizationError, authError.code == .canceled {
            onCancel?()
        } else {
            onError?(error.localizedDescription)
        }
    }
}

// MARK: Apple presentation anchor

extension IosSocialBridge: ASAuthorizationControllerPresentationContextProviding {
    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        let scene = UIApplication.shared.connectedScenes
            .first { $0.activationState == .foregroundActive } as? UIWindowScene
        return scene?.windows.first { $0.isKeyWindow } ?? ASPresentationAnchor()
    }
}
