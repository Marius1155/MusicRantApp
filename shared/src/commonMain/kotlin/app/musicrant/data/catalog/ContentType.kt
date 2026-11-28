package app.musicrant.data.catalog

/**
 * Backend content_type strings. Note `PERFORMANCE` reviews use "performance_videos"
 * while its detail path is "/performances/{id}" (see CatalogApi).
 */
object ContentType {
    const val SONGS = "songs"
    const val PROJECTS = "projects"
    const val ARTISTS = "artists"
    const val MUSIC_VIDEOS = "music_videos"
    const val PERFORMANCE_VIDEOS = "performance_videos"
    const val EVENTS = "events"
    const val EVENT_SERIES = "event_series"
    const val COVERS = "covers"

    /** Reviewable objects get a star average + a reviews list. */
    val REVIEWABLE = setOf(PROJECTS, SONGS, COVERS, MUSIC_VIDEOS, PERFORMANCE_VIDEOS, EVENTS)

    /**
     * Types whose artwork is a 16:9 video thumbnail rather than square cover art.
     * Cropping one of these to a square would cut the sides off the frame, so every surface
     * that draws artwork asks here instead of assuming 1:1.
     */
    val WIDE = setOf(MUSIC_VIDEOS, PERFORMANCE_VIDEOS)

    fun isWide(contentType: String) = contentType in WIDE
}
