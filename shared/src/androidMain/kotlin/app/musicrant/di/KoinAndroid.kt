package app.musicrant.di

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.musicrant.core.social.AndroidSocialSignIn
import app.musicrant.core.social.SocialSignIn
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

fun initKoin(context: Context) {
    val app = startKoin {
        androidContext(context)
        modules(sharedModule, androidPlatformModule)
    }
    // Instantiate eagerly so it starts tracking the session before the first token arrives.
    app.koin.get<app.musicrant.core.push.PushController>()
}

private const val SECURE_PREFS = "musicrant_secure_prefs"
private const val PLAIN_PREFS = "musicrant_prefs"

private val androidPlatformModule = module {
    single<HttpClientEngine> { OkHttp.create() }
    single(DEBUG_BUILD) { (androidContext().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    single<SocialSignIn> { AndroidSocialSignIn(androidContext()) }
    // Ordinary app data (theme, search history, drafts, ...): plain private prefs (D19).
    single<Settings> {
        SharedPreferencesSettings(androidContext().getSharedPreferences(PLAIN_PREFS, Context.MODE_PRIVATE))
    }
    // Tokens only, encrypted with a Keystore key (and backups are off, S43).
    single<Settings>(SECURE_SETTINGS) {
        val context: Context = androidContext()
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        fun open() = EncryptedSharedPreferences.create(
            context,
            SECURE_PREFS,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        // The file can outlive its Keystore key (restored from a backup, or the key was wiped
        // by the OS). It is unreadable then and opening it throws on every launch, so start
        // again signed out instead of crashing forever.
        val prefs = runCatching { open() }.getOrElse {
            context.deleteSharedPreferences(SECURE_PREFS)
            open()
        }
        SharedPreferencesSettings(prefs)
    }
}
