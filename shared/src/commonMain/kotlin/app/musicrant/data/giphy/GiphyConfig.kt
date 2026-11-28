package app.musicrant.data.giphy

/**
 * Giphy integration config.
 *
 * The key is set as `giphy.apiKey=...` in the untracked `local.properties` and generated into
 * [LocalSecrets] at build time (see shared/build.gradle.kts). Keys come from
 * https://developers.giphy.com. Without one the GIF picker stays empty.
 */
object GiphyConfig {
    const val API_KEY = LocalSecrets.GIPHY_API_KEY

    val isConfigured: Boolean get() = API_KEY.isNotBlank()
}
