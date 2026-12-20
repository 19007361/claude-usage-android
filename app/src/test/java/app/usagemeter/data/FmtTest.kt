package app.usagemeter.data

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FmtTest {
    private val min = 60_000L

    @Test
    fun duration() {
        assertEquals("now", Fmt.duration(0))
        assertEquals("now", Fmt.duration(-5 * min))
        assertEquals("<1m", Fmt.duration(30_000))
        assertEquals("45m", Fmt.duration(45 * min))
        assertEquals("1h 30m", Fmt.duration(90 * min))
        assertEquals("2h 0m", Fmt.duration(120 * min))
        assertEquals("1d 2h", Fmt.duration(26 * 60 * min))
    }

    @Test
    fun resetsIn() {
        assertEquals("Resetting now", Fmt.resetsIn(0))
        assertEquals("Resets in 5m", Fmt.resetsIn(5 * min))
    }

    @Test
    fun ago() {
        assertEquals("just now", Fmt.ago(10_000))
        assertEquals("5 min ago", Fmt.ago(5 * min))
        assertEquals("3 h ago", Fmt.ago(180 * min))
        assertEquals("2 d ago", Fmt.ago(2 * 1440 * min))
    }

    @Test
    fun clock() {
        val zone = ZoneId.of("UTC")
        fun ms(s: String) = ZonedDateTime.parse(s).toInstant().toEpochMilli()
        val now = ms("2025-11-05T10:00:00Z[UTC]")
        val sameDay = ms("2025-11-05T14:30:00Z[UTC]")
        val later = ms("2025-11-06T09:05:00Z[UTC]") // a Thursday
        assertEquals("today 14:30", Fmt.clock(sameDay, now, zone, Locale.ENGLISH))
        assertEquals("Thu 09:05", Fmt.clock(later, now, zone, Locale.ENGLISH))
        assertEquals("today 2:30 PM", Fmt.clock(sameDay, now, zone, Locale.ENGLISH, use24h = false))
        assertEquals("Thu 9:05 AM", Fmt.clock(later, now, zone, Locale.ENGLISH, use24h = false))
    }
}
