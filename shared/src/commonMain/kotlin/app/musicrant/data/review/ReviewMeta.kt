package app.musicrant.data.review

/** Internal subscription tier codes (stable; marketing names map on top). */
object Tier {
    const val FREE = "free"
    const val LOUD = "basic"
    const val DEAFENING = "pro"
}

/**
 * Client mirror of the server's tier-based text limits (app/core/config.py). The server is the
 * authority; these only drive the live counter + soft block so a user never gets a surprise 422.
 */
object CharLimits {
    fun post(tier: String): Int = when (tier) {
        Tier.DEAFENING -> 2000
        Tier.LOUD -> 1000
        else -> 560
    }

    fun review(tier: String): Int = when (tier) {
        Tier.DEAFENING -> 20000
        Tier.LOUD -> 10000
        else -> 5000
    }

    const val SUBREVIEW = 5000
    const val TITLE = 255
}

/** A reviewable sub-category for an object type: the server enum key + a display label. */
data class SubReviewTopic(val key: String, val label: String)

/** Mirrors app/services/ratings.py TOPICS_BY_TYPE so the picker only offers valid categories. */
object SubReviewTopics {
    private val PROJECTS = listOf(
        SubReviewTopic("COHESION", "Cohesion / Flow"),
        SubReviewTopic("LYRICS", "Lyrics"),
        SubReviewTopic("PRODUCTION", "Production"),
        SubReviewTopic("VOCAL_PERFORMANCE", "Vocals"),
        SubReviewTopic("ORIGINALITY", "Originality"),
        SubReviewTopic("REPLAY_VALUE", "Replay Value"),
        SubReviewTopic("CONCEPT", "Concept / Message"),
    )
    private val SONGS = listOf(
        SubReviewTopic("LYRICS", "Lyrics"),
        SubReviewTopic("PRODUCTION", "Production"),
        SubReviewTopic("VOCAL_PERFORMANCE", "Vocals"),
        SubReviewTopic("HOOK", "Hook"),
        SubReviewTopic("REPLAY_VALUE", "Replay Value"),
    )
    private val COVERS = listOf(
        SubReviewTopic("COLOR_PALETTE", "Color Palette"),
        SubReviewTopic("COMPOSITION", "Composition"),
        SubReviewTopic("TYPOGRAPHY", "Typography"),
        SubReviewTopic("CONCEPT", "Concept"),
    )
    private val MUSIC_VIDEOS = listOf(
        SubReviewTopic("DIRECTION", "Direction"),
        SubReviewTopic("VISUALS", "Visuals"),
        SubReviewTopic("CONCEPT", "Concept"),
        SubReviewTopic("EDITING", "Editing"),
        SubReviewTopic("SONG_SYNERGY", "Song-Video Synergy"),
        SubReviewTopic("CHOREOGRAPHY", "Choreography"),
    )
    private val PERFORMANCE_VIDEOS = listOf(
        SubReviewTopic("VOCAL_PERFORMANCE", "Live Vocals"),
        SubReviewTopic("STAGE_PRESENCE", "Stage Presence"),
        SubReviewTopic("SETLIST", "Setlist"),
        SubReviewTopic("STAGING", "Staging / Production"),
        SubReviewTopic("CHOREOGRAPHY", "Choreography"),
    )
    private val EVENTS = listOf(
        SubReviewTopic("ATMOSPHERE", "Atmosphere"),
        SubReviewTopic("SETLIST", "Setlist"),
        SubReviewTopic("PRODUCTION", "Production"),
        SubReviewTopic("VENUE", "Venue"),
    )

    fun forType(contentType: String): List<SubReviewTopic> = when (contentType) {
        "projects" -> PROJECTS
        "songs" -> SONGS
        "covers" -> COVERS
        "music_videos" -> MUSIC_VIDEOS
        "performance_videos" -> PERFORMANCE_VIDEOS
        "events" -> EVENTS
        else -> emptyList()
    }

    /** Display label for a topic key as posted on [contentType] (e.g. VOCAL_PERFORMANCE -> "Live Vocals"). */
    fun label(contentType: String?, key: String): String =
        contentType?.let { ct -> forType(ct).firstOrNull { it.key.equals(key, ignoreCase = true) }?.label }
            ?: key.lowercase().split('_').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
}

/**
 * Filters for an object's reviews page (server: GET /objects/{type}/{id}/reviews). Star ranges run
 * 0.5..5 in half steps; the full range means "no filter". [topics] are ANDed — a review must have
 * rated every one — and each of those ratings must fall within the topic star range.
 */
data class ReviewFilters(
    val minStars: Float = MIN,
    val maxStars: Float = MAX,
    val topics: Set<String> = emptySet(),
    val topicMinStars: Float = MIN,
    val topicMaxStars: Float = MAX,
    val followingOnly: Boolean = false,
    val writtenOnly: Boolean = false,
) {
    val starsActive get() = minStars > MIN || maxStars < MAX
    val topicStarsActive get() = topics.isNotEmpty() && (topicMinStars > MIN || topicMaxStars < MAX)

    /** How many separate filters are on, for the badge on the Filters button. */
    val activeCount: Int
        get() = listOf(starsActive, followingOnly, writtenOnly, topicStarsActive).count { it } + topics.size

    companion object {
        const val MIN = 0.5f
        const val MAX = 5f
    }
}
