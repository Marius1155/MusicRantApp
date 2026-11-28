package app.musicrant.feature.detail

/** Formatting shared by the detail screens (ported from the old app's Swift helpers). */

/** "4.5" — one decimal, never rounded up past the real average. */
internal fun formatStars(value: Double): String {
    val r = (value * 10).toLong()
    return "${r / 10}.${r % 10}"
}

/** Catalog lengths come from MusicBrainz/YouTube in milliseconds. */
internal fun formatLength(millis: Int): String {
    if (millis <= 0) return ""
    val totalSeconds = millis / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

/** Whole minutes, the way the old app printed "13 tracks, 41 minutes". */
internal fun minutesCount(millis: Int): Int = (millis + 30_000) / 60_000

/** 1234 -> "1.2K", 3_400_000 -> "3.4M" (the old `abbreviatedCount`). */
internal fun abbreviatedCount(value: Int): String {
    val abs = if (value < 0) -value else value
    fun trim(v: Int, unit: Int, suffix: String): String {
        val whole = v / unit
        val tenth = (v % unit) * 10 / unit
        return if (whole < 10 && tenth > 0) "$whole.$tenth$suffix" else "$whole$suffix"
    }
    val body = when {
        abs >= 1_000_000_000 -> trim(abs, 1_000_000_000, "B")
        abs >= 1_000_000 -> trim(abs, 1_000_000, "M")
        abs >= 1_000 -> trim(abs, 1_000, "K")
        else -> abs.toString()
    }
    return if (value < 0) "-$body" else body
}

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

/** "2016-02-11" -> "February 11, 2016"; anything unparseable comes back unchanged. */
internal fun formatReleaseDate(iso: String?): String? {
    val parts = iso?.take(10)?.split('-') ?: return null
    if (parts.size != 3) return iso
    val month = parts[1].toIntOrNull() ?: return iso
    val day = parts[2].toIntOrNull() ?: return iso
    if (month !in 1..12) return iso
    return "${MONTHS[month - 1]} $day, ${parts[0]}"
}

internal fun releaseYear(iso: String?): String? = iso?.take(4)?.takeIf { it.length == 4 }

/** "A, B & C" — the old ProjectArtistNameView's joining rule. */
internal fun joinArtistNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> names.dropLast(1).joinToString(", ") + " & " + names.last()
}

internal fun trackWord(count: Int): String = if (count == 1) "track" else "tracks"

/** "MUSIC_FESTIVAL" -> "Music Festival" (the old `readableEnum`). */
internal fun readableEnum(value: String?): String? = value?.takeIf { it.isNotBlank() }
    ?.split('_', ' ')
    ?.joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }

/** Genres come from MusicBrainz in lowercase ("alternative rock"); we show them capitalized. */
fun genreLabelPublic(title: String): String = genreLabel(title)

internal fun genreLabel(title: String): String = title.split(' ').joinToString(" ") { word ->
    word.replaceFirstChar { it.uppercase() }
}
