package app.musicrant.data.catalog

/**
 * The related lists a detail page can show. Each kind knows how to fetch one page of cards, so a
 * rail (the first 10-12) and its "see all" page (everything, paged) come from the same code and
 * can never disagree about ordering or subtitles.
 */
enum class CatalogListKind {
    ARTIST_SONGS,
    ARTIST_ALBUMS,
    ARTIST_COMPILATIONS,
    ARTIST_SINGLES_EPS,
    ARTIST_MUSIC_VIDEOS,
    ARTIST_PERFORMANCES,
    ARTIST_SIMILAR,
    ARTIST_PROJECTS,
    PROJECT_MUSIC_VIDEOS,
    PROJECT_PERFORMANCES,
    MUSIC_VIDEO_PROJECTS,
    RELATED_MUSIC_VIDEOS,
    PERFORMANCE_PROJECTS,
    RELATED_PERFORMANCES,
    EVENT_SONGS,
    EVENT_ARTISTS,
    EVENT_PERFORMANCES,
    POPULAR_EVENTS,
    SERIES_EVENTS,
    SERIES_PERFORMANCES,
    SONG_MUSIC_VIDEOS,
    SONG_PERFORMANCES,
    /** Other recordings of the same work (the song page's "Alternative Versions"). */
    SONG_VERSIONS,
    GENRE_PROJECTS,
    GENRE_SONGS,
    GENRE_ARTISTS,
}

/** How a list is laid out when opened full-screen. */
enum class CatalogListStyle { GRID, ROWS }

/**
 * A resolved pointer to one related list: which kind, whose id, what to call it, and (for the
 * "more by artist" rails) which object to leave out.
 */
data class CatalogListSource(
    val kind: CatalogListKind,
    val id: Long,
    val title: String,
    val exclude: Long? = null,
) {
    val style: CatalogListStyle
        get() = when (kind) {
            CatalogListKind.ARTIST_SONGS, CatalogListKind.EVENT_SONGS, CatalogListKind.GENRE_SONGS,
            CatalogListKind.SONG_VERSIONS ->
                CatalogListStyle.ROWS
            else -> CatalogListStyle.GRID
        }
}

/** One page of cards plus how many exist in total, so callers can show "see all" / stop paging. */
data class CardPage(val cards: List<CardData>, val total: Int)

/** Fetches one page of [source] and shapes the cards the way the old app labeled them. */
suspend fun CatalogRepository.cardPage(source: CatalogListSource, limit: Int, offset: Int = 0): CardPage =
    when (source.kind) {
        CatalogListKind.ARTIST_SONGS ->
            artistSongs(source.id, limit, offset).page { it.toCard().withArtists(it.artists) }
        CatalogListKind.ARTIST_ALBUMS ->
            artistProjects(source.id, kind = "album", sort = "recent", limit = limit, offset = offset)
                .page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_COMPILATIONS ->
            artistProjects(source.id, kind = "compilation", sort = "recent", limit = limit, offset = offset)
                .page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_SINGLES_EPS ->
            artistProjects(source.id, kind = "single_ep", sort = "recent", limit = limit, offset = offset)
                .page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_PROJECTS ->
            artistProjects(source.id, exclude = source.exclude, limit = limit, offset = offset)
                .page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_MUSIC_VIDEOS ->
            artistMusicVideos(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_PERFORMANCES ->
            artistPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.ARTIST_SIMILAR ->
            similarArtists(source.id, limit, offset).page { it.toCard().copy(subtitle = "") }
        CatalogListKind.PROJECT_MUSIC_VIDEOS ->
            projectMusicVideos(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.PROJECT_PERFORMANCES ->
            projectPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.MUSIC_VIDEO_PROJECTS ->
            musicVideoProjects(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.RELATED_MUSIC_VIDEOS ->
            relatedMusicVideos(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.PERFORMANCE_PROJECTS ->
            performanceProjects(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.RELATED_PERFORMANCES ->
            relatedPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.EVENT_SONGS ->
            eventSongs(source.id, limit, offset).page { it.toCard().withArtists(it.artists) }
        CatalogListKind.EVENT_ARTISTS ->
            eventArtists(source.id, limit, offset).page { it.toCard().copy(subtitle = "") }
        CatalogListKind.EVENT_PERFORMANCES ->
            eventPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.POPULAR_EVENTS ->
            popularEvents(source.exclude, limit, offset).page { it.toCard().withPlaceAndDate(it.location, it.date) }
        CatalogListKind.SERIES_EVENTS ->
            seriesEvents(source.id, source.exclude, limit, offset).page { it.toCard().withPlaceAndDate(it.location, it.date) }
        CatalogListKind.SERIES_PERFORMANCES ->
            seriesPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.SONG_MUSIC_VIDEOS ->
            songMusicVideos(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.SONG_PERFORMANCES ->
            songPerformances(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.SONG_VERSIONS ->
            songVersions(source.id, limit, offset).page { it.toCard().withArtists(it.artists) }
        CatalogListKind.GENRE_PROJECTS ->
            genreProjects(source.id, limit, offset).page { it.toCard().withYear(it.releaseDate) }
        CatalogListKind.GENRE_SONGS ->
            genreSongs(source.id, limit, offset).page { it.toCard().withArtists(it.artists) }
        CatalogListKind.GENRE_ARTISTS ->
            genreArtists(source.id, limit, offset).page { it.toCard().copy(subtitle = "") }
    }

private fun <T> PagedList<T>.page(toCard: (T) -> CardData) = CardPage(items.map(toCard), total)

private fun CardData.withYear(releaseDate: String?): CardData =
    copy(subtitle = releaseDate?.take(4)?.takeIf { it.length == 4 }.orEmpty())

internal fun CardData.withArtists(artists: List<ArtistCredit>): CardData =
    copy(subtitle = artists.sortedBy { it.position }.joinToString(", ") { it.name })

private fun CardData.withPlaceAndDate(location: String?, date: String?): CardData =
    copy(subtitle = listOfNotNull(location?.ifBlank { null }, date).joinToString(" · "))
