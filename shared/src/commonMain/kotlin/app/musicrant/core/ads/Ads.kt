package app.musicrant.core.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow

/**
 * The Google Mobile Ads SDK (AdMob) on this platform.
 *
 * [start] runs Google's consent flow first (the UMP form, only shown where the law asks for it:
 * EEA, UK, Switzerland, some US states), then starts the SDK. Consent only decides whether ads
 * are *personalized*: a user who declines still gets ads, just non-personalized ones. Only the
 * paid tiers turn them off, and that is decided before [start] is ever called.
 */
expect object Ads {
    /** Consent gathered (or not needed) and the SDK started: ads can be requested. */
    val ready: StateFlow<Boolean>

    /** The user is in a region where Settings must offer a way to change their ad consent. */
    val privacyOptionsRequired: StateFlow<Boolean>

    /** Gathers consent if needed, then starts the SDK. Safe to call repeatedly. */
    fun start()

    /** Google's form for changing ad consent (the Settings "Ad privacy choices" row). */
    fun showPrivacyOptions()
}

/**
 * A native ad drawn like a feed post, for the ad at [slotKey]. Draws nothing until an ad has
 * loaded, and nothing at all if none does, so a slot without an ad leaves no gap.
 */
@Composable
expect fun NativeAdSlot(slotKey: String, modifier: Modifier = Modifier)
