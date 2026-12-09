package app.usagemeter.data

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertsTest {
    private val zone = ZoneId.of("UTC")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun afternoonResetNotifiesThreeHoursBefore() {
        assertEquals(at(2026, 12, 9, 10, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 13, 0), zone = zone))
    }

    @Test fun exactlySevenAmIsAllowed() {
        assertEquals(at(2026, 12, 9, 7, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 10, 0), zone = zone))
    }

    @Test fun earlyMorningResetNotifiesEveningBefore() {
        assertEquals(at(2026, 12, 8, 20, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 8, 0), zone = zone))
    }

    @Test fun justAfterMidnightResetNotifiesEveningBefore() {
        assertEquals(at(2026, 12, 8, 20, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 1, 0), zone = zone))
    }

    @Test fun lateEveningResetStillNotifiesSameEvening() {
        // 3h before 23:30 is 20:30, which is fine.
        assertEquals(at(2026, 12, 9, 20, 30), Alerts.expiryNotifyAt(at(2026, 12, 9, 23, 30), zone = zone))
    }

    @Test fun monthBoundaryEveningBefore() {
        assertEquals(at(2026, 12, 31, 20, 0), Alerts.expiryNotifyAt(at(2027, 1, 1, 6, 0), zone = zone))
    }

    @Test fun customLeadAndQuietHours() {
        // 6h before a 10:00 reset is 04:00, inside quiet 23-08, so 21:00 the evening before.
        assertEquals(
            at(2026, 12, 8, 21, 0),
            Alerts.expiryNotifyAt(at(2026, 12, 9, 10, 0), leadHours = 6, quietStart = 23, quietEnd = 8, zone = zone),
        )
    }

    @Test fun noQuietHoursWhenStartEqualsEnd() {
        assertEquals(
            at(2026, 12, 9, 3, 0),
            Alerts.expiryNotifyAt(at(2026, 12, 9, 6, 0), quietStart = 0, quietEnd = 0, zone = zone),
        )
    }

    @Test fun quietHoursWrapMidnight() {
        assert(Alerts.isQuiet(23, 22, 7))
        assert(Alerts.isQuiet(3, 22, 7))
        assert(!Alerts.isQuiet(7, 22, 7))
        assert(!Alerts.isQuiet(12, 22, 7))
    }
}
