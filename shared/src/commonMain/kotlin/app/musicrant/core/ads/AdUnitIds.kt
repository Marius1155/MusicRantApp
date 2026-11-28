package app.musicrant.core.ads

/**
 * AdMob native ad-unit IDs (AdMob console → Apps → [app] → Ad units). The app IDs (the ones with
 * a "~") go in AndroidManifest.xml and Info.plist instead.
 *
 * While these are blank, and always in debug builds, Google's sample units are used: they serve
 * real-looking ads labelled "Test Ad" and never pay out. Tapping your own live ads gets an
 * AdMob account suspended, which is why debug builds never use the real units.
 */
object AdUnitIds {
    const val ANDROID_NATIVE = ""
    const val IOS_NATIVE = ""

    internal const val ANDROID_TEST_NATIVE = "ca-app-pub-3940256099942544/2247696110"
    internal const val IOS_TEST_NATIVE = "ca-app-pub-3940256099942544/3986624511"
}
