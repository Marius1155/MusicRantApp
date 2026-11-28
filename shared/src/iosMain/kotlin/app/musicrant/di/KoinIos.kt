package app.musicrant.di

import app.musicrant.core.social.IosSocialSignIn
import app.musicrant.core.social.SocialSignIn
import app.musicrant.core.social.SocialSignInBridge
import com.russhwolf.settings.KeychainSettings
import com.russhwolf.settings.NSUserDefaultsSettings
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSUserDefaults
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService
import com.russhwolf.settings.Settings
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import org.koin.core.context.startKoin
import org.koin.dsl.module

@Suppress("unused") // called from Swift
fun initKoinIos(socialBridge: SocialSignInBridge) {
    val app = startKoin {
        modules(sharedModule, iosPlatformModule(socialBridge))
    }
    // Instantiate eagerly so it starts tracking the session before the first token arrives.
    app.koin.get<app.musicrant.core.push.PushController>()
}

/**
 * Before D19 every setting, tokens included, lived in one Keychain service with the default
 * accessibility, which survives uninstalling and rides along in backups. Cleared once: the
 * one-time cost is being signed out and losing the theme and search history.
 */
@OptIn(com.russhwolf.settings.ExperimentalSettingsImplementation::class)
private fun retireOldKeychain() {
    val defaults = NSUserDefaults.standardUserDefaults
    if (defaults.boolForKey("keychain_retired_d19")) return
    runCatching { KeychainSettings(service = "app.musicrant.tokens").clear() }
    defaults.setBool(true, forKey = "keychain_retired_d19")
}

@OptIn(com.russhwolf.settings.ExperimentalSettingsImplementation::class, kotlinx.cinterop.ExperimentalForeignApi::class)
private fun iosPlatformModule(bridge: SocialSignInBridge) = module {
    // No OS-level response cache: NSURLSession's default URLCache replayed API responses that
    // had no Cache-Control, so fresh posts and pictures sometimes didn't show. Images have
    // their own cache (Coil), and Cloudflare caches the public catalog.
    single<HttpClientEngine> {
        Darwin.create {
            configureSession {
                setURLCache(null)
                setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
            }
        }
    }
    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    single(DEBUG_BUILD) { Platform.isDebugBinary }
    // Tokens only, in the Keychain, readable once the phone has been unlocked after a restart
    // (pushes and background work keep working) and never put in a backup or moved to another
    // phone: a restored backup used to copy the session, which D2 then sees as a stolen token.
    single<Settings>(SECURE_SETTINGS) {
        KeychainSettings(
            kSecAttrService to CFBridgingRetain("app.musicrant.session"),
            kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        )
    }
    // Everything else (theme, search history, drafts, ...) is ordinary app data: faster than
    // the Keychain, and gone when the app is uninstalled (audit D19).
    single<Settings> {
        retireOldKeychain()
        NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults)
    }
    single<SocialSignIn> { IosSocialSignIn(bridge) }
}
