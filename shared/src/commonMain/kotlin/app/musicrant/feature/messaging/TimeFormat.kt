package app.musicrant.feature.messaging

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Parses a server timestamp. Realtime events used to carry "2026-09-27 19:11:42+00:00" (a space
 * where ISO-8601 has "T"), which the strict parser rejects; that is what left some "Today"
 * separators empty. Both forms are accepted.
 */
@OptIn(ExperimentalTime::class)
internal fun parseServerTime(iso: String?): Instant? {
    if (iso.isNullOrBlank()) return null
    val normalized = if (iso.length > 10 && iso[10] == ' ') iso.substring(0, 10) + "T" + iso.substring(11) else iso
    return runCatching { Instant.parse(normalized) }.getOrNull()
}

/** Local date-time of [instant] in [zone] (kotlinx-datetime's own Instant does the conversion). */
@OptIn(ExperimentalTime::class)
private fun localOf(instant: Instant, zone: TimeZone) =
    kotlinx.datetime.Instant.fromEpochMilliseconds(instant.toEpochMilliseconds()).toLocalDateTime(zone)

/** Compact relative time ("now", "5m", "3h", "2d", "1w") from an ISO-8601 timestamp. */
@OptIn(ExperimentalTime::class)
fun relativeTime(iso: String?): String {
    val instant = parseServerTime(iso) ?: return ""
    val secs = (Clock.System.now() - instant).inWholeSeconds
    return when {
        secs < 60 -> "now"
        secs < 3600 -> "${secs / 60}m"
        secs < 86_400 -> "${secs / 3600}h"
        secs < 604_800 -> "${secs / 86_400}d"
        else -> "${secs / 604_800}w"
    }
}

private fun Int.pad2(): String = if (this < 10) "0$this" else "$this"

/** Clock time alone ("14:05"). The swipe-reveal sits next to a message whose day is already
 * established by the separator above it, so repeating the date there is noise. */
@OptIn(ExperimentalTime::class)
fun timeOnly(iso: String?): String {
    val ldt = parseServerTime(iso)?.let { localOf(it, TimeZone.currentSystemDefault()) } ?: return ""
    return "${ldt.hour.pad2()}:${ldt.minute.pad2()}"
}

/** "Today" / "Yesterday" / a date, for the separator between days of conversation. */
@OptIn(ExperimentalTime::class)
fun dayLabel(iso: String?): String {
    val zone = TimeZone.currentSystemDefault()
    val day = parseServerTime(iso)?.let { localOf(it, zone) }?.date ?: return ""
    val today = localOf(Clock.System.now(), zone).date
    val daysAgo = (today.toEpochDays() - day.toEpochDays()).toInt()
    return when {
        daysAgo == 0 -> "Today"
        daysAgo == 1 -> "Yesterday"
        // Inside the last week the weekday alone is enough to place it.
        daysAgo in 2..6 -> day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        else -> "${day.dayOfMonth.pad2()}/${day.monthNumber.pad2()}/${day.year}"
    }
}


/** How long two messages from one sender can be apart and still read as one run. */
private const val GROUPING_WINDOW_MINUTES = 5

/** Whether two ISO-8601 timestamps land on the same day *for the reader*.
 *
 * Compares local dates, not the UTC prefix: the separator this drives is labelled by
 * [dayLabel], which converts to the device timezone. Comparing raw UTC meant an evening
 * message east of Greenwich shared a "day" with the morning before it, so the boundary fell in
 * the wrong place - or a header read "Today" over yesterday's messages.
 */
@OptIn(ExperimentalTime::class)
fun sameDay(a: String, b: String): Boolean {
    val zone = TimeZone.currentSystemDefault()
    val dayA = parseServerTime(a)?.let { localOf(it, zone) }?.date
    val dayB = parseServerTime(b)?.let { localOf(it, zone) }?.date
    // Unparseable input: fall back to the prefix rather than inventing a separator.
    if (dayA == null || dayB == null) return a.take(10) == b.take(10)
    return dayA == dayB
}

/** Minutes after sending that a text message can still be edited; the server enforces the same. */
private const val EDIT_WINDOW_MINUTES = 15

/** Whether a message sent at [iso] is still inside the edit window. Unparseable -> not editable. */
@OptIn(ExperimentalTime::class)
fun withinEditWindow(iso: String): Boolean {
    val sent = parseServerTime(iso) ?: return false
    return (Clock.System.now() - sent).inWholeMinutes < EDIT_WINDOW_MINUTES
}

@OptIn(ExperimentalTime::class)
fun withinGroupingWindow(earlier: String, later: String): Boolean {
    val a = parseServerTime(earlier) ?: return false
    val b = parseServerTime(later) ?: return false
    return (b - a).inWholeMinutes < GROUPING_WINDOW_MINUTES
}
