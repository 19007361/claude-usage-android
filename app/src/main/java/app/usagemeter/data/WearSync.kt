package app.usagemeter.data

import android.content.Context
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sends the current usage to the watch tile over the Wear Data Layer.
 * Only percentages, reset times and status go to the watch: never the cookie.
 * Paths are shared with wear/.../WatchStore.kt.
 */
object WearSync {
    const val PATH_USAGE = "/usage"
    const val PATH_REFRESH = "/refresh"

    fun push(ctx: Context, s: UiState) {
        runCatching {
            val req = PutDataMapRequest.create(PATH_USAGE).apply {
                dataMap.putBoolean("signed_in", s.signedIn)
                dataMap.putString("status", s.status.name)
                dataMap.putBoolean("show_remaining", s.settings.showRemaining)
                s.snapshot?.let {
                    dataMap.putDouble("five_pct", it.fiveHour.percent)
                    dataMap.putLong("five_reset", it.fiveHour.resetsAt ?: 0L)
                    dataMap.putDouble("week_pct", it.sevenDay.percent)
                    dataMap.putLong("week_reset", it.sevenDay.resetsAt ?: 0L)
                    dataMap.putLong("fetched_at", it.fetchedAt)
                }
                // Always differs, so the watch is notified even when numbers are unchanged.
                dataMap.putLong("sent_at", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(ctx.applicationContext).putDataItem(req)
        }
    }
}

/** The watch tile was tapped (or has no data yet): refresh and push. */
class WearRefreshService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearSync.PATH_REFRESH) return
        val repo = UsageRepository.get(this)
        // Runs on a background thread owned by the service.
        runBlocking { withTimeoutOrNull(45_000) { repo.refresh(force = false) } }
        WearSync.push(this, repo.state.value)
    }
}
