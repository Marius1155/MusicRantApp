package app.musicrant.feature.messaging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class TimeFormatTest {
    @Test
    fun realtimeStyleTimestampsParse() {
        // What the websocket used to send: a space instead of "T".
        assertNotNull(parseServerTime("2026-09-27 19:11:42.602694+00:00"))
        assertNotNull(parseServerTime("2026-09-27T19:11:42.602694+00:00"))
        assertEquals(parseServerTime("2026-09-27 19:11:42+00:00"), parseServerTime("2026-09-27T19:11:42+00:00"))
    }

    @Test
    fun aMessageFromJustNowIsLabelledToday() {
        val now = Clock.System.now().toString()
        assertEquals("Today", dayLabel(now))
        assertEquals("Today", dayLabel(now.replaceFirst('T', ' ')))
        assertTrue(sameDay(now, now.replaceFirst('T', ' ')))
    }
}
