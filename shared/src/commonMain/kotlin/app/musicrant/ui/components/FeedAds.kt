package app.musicrant.ui.components

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.musicrant.core.ads.Ads
import app.musicrant.core.ads.NativeAdSlot
import app.musicrant.data.config.AppConfigRepository
import app.musicrant.data.config.AppConfigResponse
import org.koin.compose.koinInject

/**
 * How many posts sit between ads on this screen, or null for no ads: a paid tier, the server's
 * kill switch (/app-config), or the SDK not started yet. The first call for a free user is what
 * starts the SDK, and with it Google's consent form where one is required.
 */
@Composable
fun rememberAdInterval(): Int? {
    if (Tiers.rank(LocalCurrentUserTier.current) > 0) return null
    val config: AppConfigRepository = koinInject()
    val serverConfig by produceState<AppConfigResponse?>(initialValue = null) {
        value = config.get()
    }
    val cfg = serverConfig ?: return null
    if (!cfg.adsEnabled || cfg.adInterval <= 0) return null
    LaunchedEffect(Unit) { Ads.start() }
    val ready by Ads.ready.collectAsState()
    return if (ready) cfg.adInterval else null
}

/**
 * [items] with a native ad after every [adInterval] of them (none when it's null). Never one
 * at the very top, and never one trailing a short page: an ad only follows a full run of posts.
 * Slots are keyed by [placement] and position, so an ad keeps its place (and isn't reloaded)
 * as the list pages in more posts or scrolls back.
 */
fun <T> LazyListScope.itemsWithAds(
    items: List<T>,
    key: (T) -> Any,
    adInterval: Int?,
    placement: String,
    itemContent: @Composable LazyItemScope.(T) -> Unit,
) {
    if (adInterval == null) {
        items(items, key = key, itemContent = itemContent)
        return
    }
    items.chunked(adInterval).forEachIndexed { index, run ->
        items(run, key = key, itemContent = itemContent)
        if (run.size == adInterval) {
            val slot = "$placement-$index"
            item(key = "ad-$slot", contentType = "ad") { NativeAdSlot(slot) }
        }
    }
}
