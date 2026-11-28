package app.musicrant.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import app.musicrant.data.catalog.ContentType
import app.musicrant.ui.theme.AppIcons

/**
 * Every catalog type has one glyph, and it goes in front of the object's name wherever that name
 * appears — cards, rails, reviews, pickers — so you can tell an album from a performance at a
 * glance without reading a word. This is the single source of that mapping.
 */
fun contentIcon(contentType: String): ImageVector = when (contentType) {
    ContentType.PROJECTS -> AppIcons.Disc
    ContentType.SONGS -> AppIcons.MusicNote
    ContentType.ARTISTS -> AppIcons.Person
    ContentType.MUSIC_VIDEOS -> AppIcons.Movie
    ContentType.PERFORMANCE_VIDEOS -> AppIcons.Mic
    ContentType.EVENTS -> AppIcons.Calendar
    ContentType.EVENT_SERIES -> AppIcons.ListStar
    ContentType.COVERS -> AppIcons.Image
    else -> AppIcons.MusicNote
}

/** The human name of a type, as shown on labels ("Album", "Music video"). */
fun contentTypeLabel(contentType: String): String = when (contentType) {
    ContentType.PROJECTS -> "Album"
    ContentType.SONGS -> "Song"
    ContentType.ARTISTS -> "Artist"
    ContentType.MUSIC_VIDEOS -> "Music Video"
    ContentType.PERFORMANCE_VIDEOS -> "Performance"
    ContentType.EVENTS -> "Event"
    ContentType.EVENT_SERIES -> "Event Series"
    ContentType.COVERS -> "Cover"
    else -> contentType.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
