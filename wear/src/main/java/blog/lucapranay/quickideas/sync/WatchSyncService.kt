package blog.lucapranay.quickideas.sync

import android.util.Log
import blog.lucapranay.quickideas.data.WatchTags
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/** Woken by the watch system only: when the phone becomes reachable, and when it confirms a recording. */
class WatchSyncService : WearableListenerService() {

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        Log.i("QuickIdeas", "phone link changed: " + capabilityInfo.nodes.joinToString { "${it.displayName} nearby=${it.isNearby}" })
        if (capabilityInfo.name == PhoneSync.RECEIVER_CAPABILITY && capabilityInfo.nodes.any { it.isNearby }) {
            // Listener callbacks run on a background thread, so waiting here is allowed.
            runBlocking { PhoneSync.sendPending(this@WatchSyncService) }
        }
    }

    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { WatchTags.takeFrom(this, it.dataItem) }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == PhoneSync.ACK_PATH) PhoneSync.confirmed(this, String(event.data))
    }
}
