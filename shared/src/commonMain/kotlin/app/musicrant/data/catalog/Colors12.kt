package app.musicrant.data.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The 12 adaptive colors carried by every visual entity (matches the API Colors12).
 * Each is a "#RRGGBB" string; the theme layer resolves the right pair per light/dark.
 */
@Serializable
data class Colors12(
    @SerialName("primary_color_light") val primaryLight: String,
    @SerialName("primary_color_dark") val primaryDark: String,
    @SerialName("secondary_color_light") val secondaryLight: String,
    @SerialName("secondary_color_dark") val secondaryDark: String,
    @SerialName("primary_color_light_text") val primaryLightText: String,
    @SerialName("primary_color_light_star") val primaryLightStar: String,
    @SerialName("primary_color_dark_text") val primaryDarkText: String,
    @SerialName("primary_color_dark_star") val primaryDarkStar: String,
    @SerialName("secondary_color_light_text") val secondaryLightText: String,
    @SerialName("secondary_color_light_star") val secondaryLightStar: String,
    @SerialName("secondary_color_dark_text") val secondaryDarkText: String,
    @SerialName("secondary_color_dark_star") val secondaryDarkStar: String,
)
