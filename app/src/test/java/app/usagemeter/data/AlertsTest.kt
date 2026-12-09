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
        assertEquals(at(2026, 12, 9, 10, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 13, 0), zone))
    }

    @Test fun exactlySevenAmIsAllowed() {
        assertEquals(at(2026, 12, 9, 7, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 10, 0), zone))
    }

    @Test fun earlyMorningResetNotifiesEveningBefore() {
        assertEquals(at(2026, 12, 8, 20, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 8, 0), zone))
    }

    @Test fun justAfterMidnightResetNotifiesEveningBefore() {
        assertEquals(at(2026, 12, 8, 20, 0), Alerts.expiryNotifyAt(at(2026, 12, 9, 1, 0), zone))
    }

    @Test fun lateEveningResetStillNotifiesSameEvening() {
        // 3h before 23:30 is 20:30, which is fine.
        assertEquals(at(2026, 12, 9, 20, 30), Alerts.expiryNotifyAt(at(2026, 12, 9, 23, 30), zone))
    }

    @Test fun monthBoundaryEveningBefore() {
        assertEquals(at(2026, 12, 31, 20, 0), Alerts.expiryNotifyAt(at(2027, 1, 1, 6, 0), zone))
    }
}
