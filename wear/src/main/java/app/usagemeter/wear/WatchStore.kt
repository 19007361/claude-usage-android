package app.usagemeter.wear

import android.content.Context
import androidx.core.content.edit
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.Wearable

/** Paths shared with the phone app (app/.../data/WearSync.kt). */
const val PATH_USAGE = "/usage"
const val PATH_REFRESH = "/refresh"

/** The last usage the phone sent. Percentages are 0..100 used; times are epoch millis (0 = unknown). */
data class WatchUsage(
    val received: Boolean,
    val signedIn: Boolean,
    val status: String,
    val showRemaining: Boolean,
    val hasData: Boolean,
    val fivePct: Double,
    val fiveReset: Long,
    val weekPct: Double,
    val weekReset: Long,
    val fetchedAt: Long,
)

object WatchStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("usage", Context.MODE_PRIVATE)

    fun save(ctx: Context, m: DataMap) = prefs(ctx).edit {
        putBoolean("received", true)
        putBoolean("signed_in", m.getBoolean("signed_in", false))
        putString("status", m.getString("status", "NONE"))
        putBoolean("show_remaining", m.getBoolean("show_remaining", false))
        putBoolean("has_data", m.containsKey("fetched_at"))
        putFloat("five_pct", m.getDouble("five_pct", 0.0).toFloat())
        putLong("five_reset", m.getLong("five_reset", 0L))
        putFloat("week_pct", m.getDouble("week_pct", 0.0).toFloat())
        putLong("week_reset", m.getLong("week_reset", 0L))
        putLong("fetched_at", m.getLong("fetched_at", 0L))
    }

    fun load(ctx: Context): WatchUsage = prefs(ctx).run {
        WatchUsage(
            received = getBoolean("received", false),
            signedIn = getBoolean("signed_in", false),
            status = getString("status", "NONE") ?: "NONE",
            showRemaining = getBoolean("show_remaining", false),
            hasData = getBoolean("has_data", false),
            fivePct = getFloat("five_pct", 0f).toDouble(),
            fiveReset = getLong("five_reset", 0L),
            weekPct = getFloat("week_pct", 0f).toDouble(),
            weekReset = getLong("week_reset", 0L),
            fetchedAt = getLong("fetched_at", 0L),
        )
    }

    /** For the watch face: ask for fresh numbers when ours are over 15 min old, at most every 10 min. */
    fun requestRefreshIfStale(ctx: Context, u: WatchUsage, now: Long) {
        if (u.hasData && now - u.fetchedAt < 15 * 60_000L) return
        val p = prefs(ctx)
        if (now - p.getLong("last_auto_request", 0L) < 10 * 60_000L) return
        p.edit { putLong("last_auto_request", now) }
        requestRefresh(ctx)
    }

    /** Asks the phone app to fetch fresh numbers. At most once every 30 s. */
    fun requestRefresh(ctx: Context) {
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        if (now - p.getLong("last_request", 0L) < 30_000) return
        p.edit { putLong("last_request", now) }
        val app = ctx.applicationContext
        Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes ->
            val messages = Wearable.getMessageClient(app)
            for (node in nodes) messages.sendMessage(node.id, PATH_REFRESH, ByteArray(0))
        }
    }
}

object Fmt {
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

    /**
     * Exact reset moment as a phrase: "at 17:50" (today), "on Wed 13:00" (within the week) or
     * "on Wed 9 Dec 13:00" (6+ days away, where the weekday alone would be ambiguous).
     * 12 h clock if the watch uses it.
     */
    fun at(epochMs: Long, nowMs: Long, use24h: Boolean): String {
        val zone = java.time.ZoneId.systemDefault()
        val t = java.time.Instant.ofEpochMilli(epochMs).atZone(zone)
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val time = if (use24h) "HH:mm" else "h:mm a"
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, t.toLocalDate())
        val pattern = when {
            days == 0L -> "'at' $time"
            days < 6 -> "'on' EEE $time"
            else -> "'on' EEE d MMM $time"
        }
        return java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.getDefault()).format(t)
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
