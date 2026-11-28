package app.musicrant

import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.musicrant.core.media.newImageLoader
import app.musicrant.data.media.MediaAccess
import app.musicrant.data.messaging.QuickReactionsStore
import io.ktor.client.engine.HttpClientEngine
import app.musicrant.core.social.SocialSignIn
import app.musicrant.data.config.AppConfigRepository
import app.musicrant.data.auth.AuthRepository
import app.musicrant.data.auth.AuthState
import app.musicrant.data.profile.ProfileRepository
import app.musicrant.data.review.ReviewRepository
import app.musicrant.data.search.SearchRepository
import app.musicrant.feature.auth.AuthFlow
import app.musicrant.feature.auth.AuthViewModel
import app.musicrant.feature.main.MainScreen
import app.musicrant.feature.onboarding.ColdStartScreen
import app.musicrant.feature.onboarding.ColdStartViewModel
import app.musicrant.feature.onboarding.ProfileSetupScreen
import app.musicrant.feature.onboarding.ProfileSetupViewModel
import app.musicrant.ui.components.PostMutations
import app.musicrant.ui.components.StartupSplash
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import app.musicrant.ui.components.StartupSplashGate
import app.musicrant.ui.theme.AppTheme
import app.musicrant.ui.theme.ThemeController
import coil3.compose.setSingletonImageLoaderFactory
import kotlinx.coroutines.launch
import org.koin.compose.KoinContext
import org.koin.compose.koinInject

@Composable
fun App() {
    // Sizes every image request down to the box it is drawn into, and gives Coil a real disk
    // cache. Must run before the first AsyncImage.
    val mediaAccess: MediaAccess = koinInject()
    val httpEngine: HttpClientEngine = koinInject()
    setSingletonImageLoaderFactory { context -> newImageLoader(context, mediaAccess, httpEngine) }

    KoinContext {
        val themeController: ThemeController = koinInject()
        val themeMode by themeController.mode.collectAsStateWithLifecycle()

        AppTheme(themeMode) {
            val repo: AuthRepository = koinInject()
            val scope = rememberCoroutineScope()

            val apiClient: io.ktor.client.HttpClient = koinInject()
            LaunchedEffect(Unit) {
                app.musicrant.core.offline.Connectivity.start(apiClient)
                repo.bootstrap()
            }

            val authState by repo.state.collectAsStateWithLifecycle()

            // App-wide keyboard dismissal: there's no native "swipe to dismiss" on iOS Compose,
            // so we hide the IME when the user taps an empty area or scrolls any list. Children
            // (buttons, text fields) consume their own taps first, so only stray taps clear focus.
            val focusManager = LocalFocusManager.current
            val dismissOnScroll = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (available.y != 0f) focusManager.clearFocus()
                        return Offset.Zero
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(dismissOnScroll)
                    .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) },
            ) {
                when (val state = authState) {
                    AuthState.Loading -> Splash()
                    AuthState.LoggedOut -> {
                        val social: SocialSignIn = koinInject()
                        val appConfig: AppConfigRepository = koinInject()
                        val viewModel = viewModel { AuthViewModel(repo, social, appConfig) }
                        AuthFlow(viewModel)
                    }
                    is AuthState.LoggedIn -> SessionScope(state.user.id) {
                        when {
                            // Social signup: choose username + display name before anything else.
                            state.needsProfileSetup -> {
                                val profileRepo: ProfileRepository = koinInject()
                                val setupVm = viewModel {
                                    ProfileSetupViewModel(profileRepo, repo, state.user.username, state.user.displayName ?: "")
                                }
                                ProfileSetupScreen(setupVm, onDone = { repo.finishProfileSetup() })
                            }
                            // Must render before MainScreen: mounting MainScreen loads the feed, which
                            // the server caches for 15 min — so ratings made here wouldn't influence
                            // recommendations until then. Gate the home feed behind this step.
                            state.needsOnboarding -> {
                                val searchRepo: SearchRepository = koinInject()
                                val reviewRepo: ReviewRepository = koinInject()
                                val coldStartVm = viewModel { ColdStartViewModel(searchRepo, reviewRepo) }
                                ColdStartScreen(coldStartVm, onFinish = { repo.finishOnboarding() })
                            }
                            else -> MainScreen(
                                user = state.user,
                                onLogout = { scope.launch { repo.logout() } },
                            )
                        }
                    }
                }
                // Cold start only (see StartupSplashGate); drawn over the app while it loads.
                var splash by remember { mutableStateOf(!StartupSplashGate.played) }
                if (splash) StartupSplash(onFinished = { splash = false })
            }
        }
    }
}

/**
 * Scopes every ViewModel created inside [content] to the current login session: a fresh
 * ViewModelStore per user id, cleared when the user logs out or switches accounts. Without this
 * the app-level store would reuse the previous account's feed/search/notification ViewModels
 * (their cached content) until the process restarts.
 */
@Composable
private fun SessionScope(userId: Long, content: @Composable () -> Unit) {
    val owner = remember(userId) {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    // DM media is served only against a signed cookie, so mint one for this session and drop
    // it when the session ends.
    val mediaAccess: MediaAccess = koinInject()
    val quickReactions: QuickReactionsStore = koinInject()
    LaunchedEffect(userId) {
        mediaAccess.refresh()
        quickReactions.refresh()
    }
    DisposableEffect(userId) {
        onDispose {
            owner.viewModelStore.clear()
            PostMutations.clear()
            mediaAccess.clear()
            quickReactions.clear()
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { content() }
}

@Composable
private fun Splash() {
    // Only seen when there's no saved account to open from (first launch, or after a
    // logout) and the server can't be reached: say so after a moment instead of spinning.
    val offline by app.musicrant.core.offline.Connectivity.offline.collectAsStateWithLifecycle()
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(3_000); waited = true }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 40.dp),
            ) {
                CircularProgressIndicator()
                if (offline && waited) {
                    Text("No connection", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "We'll keep trying. Check your Wi-Fi or mobile data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    androidx.compose.material3.TextButton(onClick = app.musicrant.core.offline.Connectivity::retryNow) {
                        Text("Try again")
                    }
                }
            }
        }
    }
}
