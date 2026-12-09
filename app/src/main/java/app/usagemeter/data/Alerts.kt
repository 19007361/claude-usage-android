package app.usagemeter.data

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import app.usagemeter.MainActivity
import app.usagemeter.R
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Two kinds of notification, both set in Settings (defaults in brackets):
 *  1. A window (5-hour and/or week) reaches the threshold [90%] used. Once per window.
 *  2. The weekly window is about to reset and some of it is still unused. Once per week.
 *     Sent [3] hours before the reset. If that falls in quiet hours [22:00-07:00], it is sent
 *     2 hours before quiet hours start [20:00] on the evening before instead.
 */
object Alerts {
    private const val CHANNEL = "usage_alerts"
    /** True when [hour] is inside quiet hours [start, end), which may wrap past midnight. */
    fun isQuiet(hour: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> hour in start until end
        else -> hour >= start || hour < end
    }

    /** When to send the "week is about to reset" reminder for a reset at [resetsAt] (epoch millis). */
    fun expiryNotifyAt(
        resetsAt: Long,
        leadHours: Int = 3,
        quietStart: Int = 22,
        quietEnd: Int = 7,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val early = Instant.ofEpochMilli(resetsAt - leadHours * 3_600_000L).atZone(zone)
        if (!isQuiet(early.hour, quietStart, quietEnd)) return early.toInstant().toEpochMilli()
        // In quiet hours: send in the evening, 2 hours before quiet hours start, before that time.
        val evening = LocalTime.of(Math.floorMod(quietStart - 2, 24), 0)
        var at = early.toLocalDate().atTime(evening).atZone(zone)
        if (at.isAfter(early)) at = at.minusDays(1)
        return at.toInstant().toEpochMilli()
    }

    fun check(context: Context, prefs: SharedPreferences, snap: UsageSnapshot, settings: Settings) {
        if (!settings.alerts) {
            cancelExpiry(context)
            return
        }
        val t = settings.alertThreshold
        if (settings.alertFive) threshold(context, prefs, "five", "5-hour", snap.fiveHour, t)
        if (settings.alertWeek) threshold(context, prefs, "week", "Weekly", snap.sevenDay, t)
        if (settings.expiryReminder) expiry(context, prefs, snap.sevenDay, settings) else cancelExpiry(context)
    }

    /** Identifies a window by its reset time, rounded to the hour (the server value jitters slightly). */
    private fun windowKey(w: UsageWindow): Long = w.resetsAt?.let { (it + 1_800_000L) / 3_600_000L } ?: 0L

    private fun threshold(
        context: Context,
        prefs: SharedPreferences,
        id: String,
        name: String,
        w: UsageWindow,
        threshold: Int,
    ) {
        val key = windowKey(w)
        var last = prefs.getInt("alert_${id}_level", 0)
        if (key != prefs.getLong("alert_${id}_key", -1L)) last = 0

        val level = if (w.percent >= threshold) threshold else 0
        if (level > last) {
            val text = w.resetsAt?.let { Fmt.resetsIn(it - System.currentTimeMillis()) } ?: "Check the app for details"
            post(context, id, "$name usage at ${w.percent.roundToInt()}%", text)
        }
        prefs.edit {
            putLong("alert_${id}_key", key)
            putInt("alert_${id}_level", level)
        }
    }

    private fun expiry(context: Context, prefs: SharedPreferences, w: UsageWindow, s: Settings) {
        val reset = w.resetsAt
        if (reset == null) {
            cancelExpiry(context)
            return
        }
        val key = windowKey(w)
        if (prefs.getLong("alert_expiry_sent", -1L) == key) return
        val now = System.currentTimeMillis()
        val at = expiryNotifyAt(reset, s.expiryLeadHours, s.quietStart, s.quietEnd)
        if (now >= reset) return
        if (now < at) {
            scheduleExpiry(context, at)
            return
        }
        // Due. Nothing to remind about if the whole week is already used.
        if (w.percent >= 99.5) return
        val left = (100 - w.percent).roundToInt()
        post(
            context,
            "expiry",
            "Weekly usage resets in ${Fmt.duration(reset - now)}",
            "$left% still unused. Resets ${Fmt.clock(reset, now)}.",
        )
        prefs.edit { putLong("alert_expiry_sent", key) }
    }

    // ---------------------------------------------------------------- alarm

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        7,
        Intent(context, ExpiryReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Inexact alarm (no special permission needed); Android may delay it by a few minutes. */
    private fun scheduleExpiry(context: Context, atMillis: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarmIntent(context))
    }

    fun cancelExpiry(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    // ---------------------------------------------------------------- posting

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: String, title: String, text: String) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Usage alerts")
                .build(),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(id.hashCode(), n)
    }
}

/** Fires near the reminder time: refreshes the numbers, then lets [Alerts] decide whether to notify. */
class ExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val repo = UsageRepository.get(app)
                if (repo.state.value.signedIn) {
                    withTimeoutOrNull(40_000) { repo.refresh(force = true) }
                    repo.recheckAlerts()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
