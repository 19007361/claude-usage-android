package app.usagemeter.wear

import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/** Receives usage pushed by the phone app; redraws the tile and the watch face complications. */
class PhoneDataListener : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        var changed = false
        for (e in events) {
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == PATH_USAGE) {
                WatchStore.save(this, DataMapItem.fromDataItem(e.dataItem).dataMap)
                changed = true
            }
        }
        if (changed) {
            TileService.getUpdater(this).requestUpdate(UsageTileService::class.java)
            UsageDataSource.updateAll(this)
        }
    }
}
