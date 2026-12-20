package app.usagemeter.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Text formatting helpers. Pure Kotlin so they can be unit-tested. */
object Fmt {
    /** Follows the device's 12/24-hour setting; set by [app.usagemeter.UsageApp] and MainActivity. */
    @Volatile var is24h: Boolean = true

    /** "2h 10m", "3d 4h", "<1m", "now". */
    fun duration(ms: Long): String {
        if (ms <= 0) return "now"
        val minutes = ms / 60_000
        if (minutes < 1) return "<1m"
        val d = minutes / 1440
        val h = (minutes % 1440) / 60
        val m = minutes % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    fun resetsIn(ms: Long): String = if (ms <= 0) "Resetting now" else "Resets in ${duration(ms)}"

    /** "today 14:30" or "Thu 14:30" (or "today 2:30 PM" on a 12-hour device) in the given zone. */
    fun clock(
        epochMs: Long,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
        use24h: Boolean = is24h,
    ): String {
        val hm = if (use24h) "HH:mm" else "h:mm a"
        val t = Instant.ofEpochMilli(epochMs).atZone(zone)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return if (t.toLocalDate() == today) {
            "today " + DateTimeFormatter.ofPattern(hm, locale).format(t)
        } else {
            DateTimeFormatter.ofPattern("EEE $hm", locale).format(t)
        }
    }

    fun ago(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 1440 -> "${minutes / 60} h ago"
            else -> "${minutes / 1440} d ago"
        }
    }
}
