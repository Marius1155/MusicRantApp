package app.musicrant.core.media

/**
 * Rewrites an image URL to the smallest stored rendition that still fills the target box.
 *
 * Our media URLs end in the largest rendition that exists for that asset
 * (`…/covers/rg_x/v3/w1024.webp`), so the ceiling travels with the URL and a smaller rung can
 * always be named without asking the server what exists. LADDER must match
 * `app/services/renditions.py`.
 */
private val LADDER = intArrayOf(128, 256, 512, 1024, 2048)

private val RENDITION = Regex("""/w(\d+)\.webp$""")

/** YouTube thumbnails are hot-linked, so we get their five fixed names instead of a ladder. */
private const val YOUTUBE_HOST = "img.youtube.com"

fun sizedUrl(url: String, targetPx: Int): String {
    if (targetPx <= 0) return url
    if (url.contains(YOUTUBE_HOST)) return youtubeThumbnail(url, targetPx)

    val match = RENDITION.find(url) ?: return url
    val ceiling = match.groupValues[1].toIntOrNull() ?: return url
    val want = (LADDER.firstOrNull { it >= targetPx } ?: LADDER.last()).coerceAtMost(ceiling)
    return url.replaceRange(match.range.first, match.range.last + 1, "/w$want.webp")
}

private fun youtubeThumbnail(url: String, targetPx: Int): String {
    val slash = url.lastIndexOf('/')
    if (slash < 0) return url
    // maxresdefault is deliberately never selected: it 404s on plenty of videos.
    val name = when {
        targetPx <= 120 -> "default"
        targetPx <= 320 -> "mqdefault"
        targetPx <= 480 -> "hqdefault"
        else -> "sddefault"
    }
    return url.substring(0, slash + 1) + name + ".jpg"
}
