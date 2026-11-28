package app.musicrant.di

import app.musicrant.core.offline.OfflineCache
import app.musicrant.core.network.ExternalHttpClient
import app.musicrant.core.network.createHttpClient
import app.musicrant.core.network.createPlainClient
import app.musicrant.core.push.PushController
import app.musicrant.core.storage.TokenStore
import app.musicrant.data.push.PushApi
import app.musicrant.data.giphy.GiphyApi
import app.musicrant.data.giphy.GiphyRepository
import app.musicrant.data.giphy.GifLibrary
import app.musicrant.data.media.MediaAccess
import app.musicrant.data.media.S3Uploader
import app.musicrant.data.admin.AdminApi
import app.musicrant.data.admin.AdminRepository
import app.musicrant.data.auth.AuthApi
import app.musicrant.data.config.AppConfigApi
import app.musicrant.data.config.AppConfigRepository
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.catalog.CatalogApi
import app.musicrant.data.catalog.CatalogRepository
import app.musicrant.data.cover.CoverApi
import app.musicrant.data.cover.CoverRepository
import app.musicrant.data.video.VideoApi
import app.musicrant.data.video.VideoRepository
import app.musicrant.data.feed.FeedApi
import app.musicrant.data.feed.FeedRepository
import app.musicrant.data.notification.NotificationApi
import app.musicrant.data.notification.NotificationRepository
import app.musicrant.data.messaging.MessagingApi
import app.musicrant.data.messaging.MessagingRepository
import app.musicrant.data.messaging.MessagingSocket
import app.musicrant.data.messaging.QuickReactionsStore
import app.musicrant.core.media.MediaSaver
import app.musicrant.data.profile.ProfileApi
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.review.ReviewApi
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.search.SearchApi
import app.musicrant.data.search.SearchHistoryStore
import app.musicrant.data.search.SearchRepository
import app.musicrant.ui.theme.ThemeController
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Wiring shared across platforms. Platform modules supply `Settings` and the Ktor engine. */
/** Whether this is a debug build; each platform module supplies it. */
/** The store for tokens only (Keychain / encrypted prefs); plain Settings is everything else. */
val SECURE_SETTINGS = org.koin.core.qualifier.named("secure_settings")

val DEBUG_BUILD = named("debugBuild")

val sharedModule = module {
    single { TokenStore(get(SECURE_SETTINGS)) }
    single { createHttpClient(get(), get(), logRequests = get(DEBUG_BUILD)) }
    single { AppConfigApi(get()) }
    single { AppConfigRepository(get()) }
    single { AuthApi(get(), get()) }
    single { AuthRepository(get(), get(), get(), get(), get()) }
    single { PushApi(get(), get()) }
    single { PushController(get(), get()) }

    single { CatalogApi(get()) }
    single { CatalogRepository(get()) }
    single { SearchApi(get()) }
    single { SearchHistoryStore(get()) }
    single { app.musicrant.data.profile.DesignDraftStore(get()) }
    single { SearchRepository(get(), get()) }
    single { ReviewApi(get()) }
    single { ReviewRepository(get()) }
    single { FeedApi(get()) }
    single { OfflineCache() }
    single { FeedRepository(get(), get()) }
    single { NotificationApi(get()) }
    single { NotificationRepository(get(), get()) }
    single { ProfileApi(get()) }
    single { ProfileRepository(get(), get(), get(), get(), get()) }
    single { MessagingApi(get()) }
    single { MessagingRepository(get(), get()) }
    single { MessagingSocket(get(), get()) }
    single { QuickReactionsStore(get(), get()) }
    single { MediaSaver(get(), get()) }
    single { ExternalHttpClient(createPlainClient(get())) }
    single { MediaAccess(get()) }
    single { S3Uploader(get()) }
    single { VideoApi(get()) }
    single { VideoRepository(get()) }
    single { CoverApi(get()) }
    single { CoverRepository(get(), get()) }
    single { AdminApi(get()) }
    single { AdminRepository(get(), get(), get()) }
    single { GiphyApi(get()) }
    single { GiphyRepository(get()) }
    single { GifLibrary(get()) }
    single { app.musicrant.data.media.VideoProcessing(get(), get()) }
    single { app.musicrant.feature.compose.PostUploader(get(), get(), get()) }

    single { ThemeController(get()) }
}
