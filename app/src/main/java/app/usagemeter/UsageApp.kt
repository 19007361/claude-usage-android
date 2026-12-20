package app.usagemeter

import android.app.Application
import app.usagemeter.data.Scheduler
import app.usagemeter.data.UsageRepository

class UsageApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app.usagemeter.data.Fmt.is24h = android.text.format.DateFormat.is24HourFormat(this)
        val interval = UsageRepository.get(this).state.value.settings.intervalMinutes
        Scheduler.schedule(this, interval)
    }
}
