package app.musicrant.core.ads

import platform.UIKit.UIView

/**
 * Implemented in Swift (iosApp/AdsBridge.swift) on the GoogleMobileAds and UMP SDKs, which
 * ship as Swift packages and so can't be called from Kotlin directly.
 */
interface AdsBridge {
    /** Gathers consent (Google's form, where required), then starts the SDK. */
    fun start(listener: AdsStartListener)

    fun showPrivacyOptions()

    /**
     * A post-shaped native ad view for [slotKey], reusing that slot's ad if it's still fresh.
     * Reports the height it needs through [listener] once an ad is in; until then (and for good
     * if none loads) it needs 0.
     */
    fun makeNativeAdView(slotKey: String, adUnitId: String, style: NativeAdStyle, listener: NativeAdViewListener): UIView

    /** Re-applies the theme colors (light/dark switch, accent change). */
    fun restyle(view: UIView, style: NativeAdStyle)
}

interface AdsStartListener {
    fun onReady()
    fun onPrivacyOptionsRequired(required: Boolean)
}

interface NativeAdViewListener {
    fun onHeightChanged(height: Double)
}

/** The app theme's colors for the native views, as 0xAARRGGBB. */
class NativeAdStyle(
    val text: Long,
    val muted: Long,
    val accent: Long,
    val badgeFill: Long,
    val divider: Long,
)

internal var adsBridge: AdsBridge? = null

@Suppress("unused") // called from Swift at launch
fun installAdsBridge(bridge: AdsBridge) {
    adsBridge = bridge
}
