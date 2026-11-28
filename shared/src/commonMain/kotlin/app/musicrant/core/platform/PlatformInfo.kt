package app.musicrant.core.platform

/** Platform identity used to fill the optional `device` block on auth calls. */
interface PlatformInfo {
    /** "android" or "ios". */
    val os: String

    /** Human-readable model name, shown in the manage-devices screen. */
    val deviceName: String

    /** The app's version, as shown in Settings ("1.0 (12)"). */
    val appVersion: String
}

expect fun platformInfo(): PlatformInfo
