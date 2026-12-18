package app.usagemeter.wear

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import kotlin.math.roundToInt

private const val FIVE_HOURS_MS = 5 * 60 * 60_000L
private const val WEEK_MS = 7 * 24 * 60 * 60_000L

/**
 * Usage as RANGED_VALUE complications (0..100). The Claude usage watch face (the `watchface`
 * module, Watch Face Format) draws its rings from these; any other watch face can use them too.
 *  - "usage": value = % used, text = "27% 4h 0m" (follows the phone's used/remaining setting).
 *  - "pace": value = % of the window that has passed (where the white dot goes).
 * Tapping one asks the phone for fresh numbers.
 */
abstract class UsageDataSource(private val week: Boolean, private val pace: Boolean) :
    SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.RANGED_VALUE) return null
        val v = if (pace) 40f else if (week) 35f else 60f
        return ranged(v, if (pace) "" else "${v.roundToInt()}% 2h 0m")
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val u = WatchStore.load(this)
        val now = System.currentTimeMillis()
        WatchStore.requestRefreshIfStale(this, u, now)
        if (!u.hasData || !u.signedIn) {
            return if (pace) NoDataComplicationData() else ranged(0f, "–")
        }
        val used = if (week) u.weekPct else u.fivePct
        val reset = if (week) u.weekReset else u.fiveReset
        if (pace) {
            if (reset <= 0) return NoDataComplicationData()
            val window = if (week) WEEK_MS else FIVE_HOURS_MS
            val elapsed = (1.0 - (reset - now).toDouble() / window).coerceIn(0.0, 1.0)
            return ranged((elapsed * 100).toFloat(), "")
        }
        val shown = (if (u.showRemaining) 100 - used else used).coerceIn(0.0, 100.0).roundToInt()
        val left = if (reset > 0) " " + Fmt.duration(reset - now) else ""
        return ranged(used.coerceIn(0.0, 100.0).toFloat(), "$shown%$left")
    }

    private fun ranged(value: Float, text: String): ComplicationData {
        val name = if (week) "Weekly" else "5-hour"
        val desc = if (pace) "$name window ${value.roundToInt()}% passed" else "$name usage $text"
        val b = RangedValueComplicationData.Builder(value, 0f, 100f, PlainComplicationText.Builder(desc).build())
            .setTitle(PlainComplicationText.Builder(if (week) "Week" else "5h").build())
            .setTapAction(refreshIntent(this))
        if (text.isNotEmpty()) b.setText(PlainComplicationText.Builder(text).build())
        return b.build()
    }

    companion object {
        private val SOURCES = listOf(
            FiveUsageSource::class.java, WeekUsageSource::class.java,
            FivePaceSource::class.java, WeekPaceSource::class.java,
        )

        /** Called when the phone sends new numbers. */
        fun updateAll(ctx: Context) {
            for (c in SOURCES) {
                ComplicationDataSourceUpdateRequester.create(ctx, ComponentName(ctx, c)).requestUpdateAll()
            }
        }

        private fun refreshIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, RefreshReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

class FiveUsageSource : UsageDataSource(week = false, pace = false)
class WeekUsageSource : UsageDataSource(week = true, pace = false)
class FivePaceSource : UsageDataSource(week = false, pace = true)
class WeekPaceSource : UsageDataSource(week = true, pace = true)

/** Tap on a usage complication: ask the phone to refresh. */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = WatchStore.requestRefresh(context)
}
