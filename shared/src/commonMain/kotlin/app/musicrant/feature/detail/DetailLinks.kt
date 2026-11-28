package app.musicrant.feature.detail

import app.musicrant.data.catalog.ArtistDetail
import app.musicrant.data.catalog.ProjectDetail

private fun links(vararg pairs: Pair<String, String?>): List<Pair<String, String>> =
    pairs.mapNotNull { (label, url) -> url?.takeIf { it.isNotBlank() }?.let { label to it } }

fun ProjectDetail.streamingLinks(): List<Pair<String, String>> = links(
    "Spotify" to spotify,
    "Apple Music" to appleMusic,
    "YouTube Music" to youtubeMusic,
    "Tidal" to tidal,
    "Deezer" to deezer,
    "SoundCloud" to soundcloud,
    "Bandcamp" to bandcamp,
)

fun ArtistDetail.streamingLinks(): List<Pair<String, String>> = links(
    "Spotify" to spotify,
    "Apple Music" to appleMusic,
    "YouTube Music" to youtubeMusic,
    "Tidal" to tidal,
    "Deezer" to deezer,
    "SoundCloud" to soundcloud,
    "Bandcamp" to bandcamp,
)

fun ArtistDetail.socialLinks(): List<Pair<String, String>> = links(
    "Website" to website,
    "Instagram" to instagram,
    "Twitter/X" to twitter,
    "TikTok" to tiktok,
    "Facebook" to facebook,
    "YouTube" to youtubeChannel,
    "Wikipedia" to wikipedia,
)
