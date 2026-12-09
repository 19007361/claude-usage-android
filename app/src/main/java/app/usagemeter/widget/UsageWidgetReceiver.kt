package app.usagemeter.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.usagemeter.data.Scheduler

class UsageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UsageWidget()

    /** First widget placed: fetch right away instead of waiting for the next scheduled run. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Scheduler.runOnce(context)
    }
}
