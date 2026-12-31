package blog.lucapranay.quickideas.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import blog.lucapranay.quickideas.data.IdeaStore
import blog.lucapranay.quickideas.record.RecorderPhase
import blog.lucapranay.quickideas.record.RecorderService
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Sends kept ideas to the phone. Called only on events (an idea was kept, a screen opened,
 * the watch system reports the phone reachable); it never checks on a timer, because the
 * phone may be away for hours and the watch must stay quiet then.
 */
object PhoneSync {
    const val RECEIVER_CAPABILITY = "quickideas_receiver"
    const val RECORDING_PATH = "/quickideas/rec/"
    const val ACK_PATH = "/quickideas/ack"

    private const val TAG = "QuickIdeas"
    /** An idea the user never decided about (screen closed) counts as kept after this long. */
    private const val UNDECIDED_KEEP_AFTER_MS = 30 * 60 * 1000L
    /** A send with no confirmation is tried again after this long. */
    private const val RETRY_AFTER_MS = 10 * 60 * 1000L

    private val mutex = Mutex()

    suspend fun sendPending(context: Context) = mutex.withLock {
        val store = IdeaStore(context)
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
        val recordingNow = (RecorderService.phase.value as? RecorderPhase.Recording)?.id
        val waiting = store.all()
            .filter { it.id != recordingNow }
            .map { if (!it.ready && now - it.createdAtMillis > UNDECIDED_KEEP_AFTER_MS) it.copy(ready = true).also(store::save) else it }
            .filter { it.ready && now - prefs.getLong("sentAt_${it.id}", 0L) > RETRY_AFTER_MS }
        if (waiting.isEmpty()) return@withLock

        val phone = try {
            Wearable.getCapabilityClient(context)
                .getCapability(RECEIVER_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                // Only a directly connected phone (Bluetooth): over Wi-Fi or the internet each try
                // waited 30 s and failed when the phone was away.
                .await().nodes.firstOrNull { it.isNearby }
        } catch (e: Exception) {
            Log.w(TAG, "could not ask for the phone", e)
            null
        } ?: return@withLock

        val channels = Wearable.getChannelClient(context)
        for (idea in waiting) {
            try {
                val path = Uri.Builder()
                    .path(RECORDING_PATH + idea.id)
                    .appendQueryParameter("tags", idea.tags.joinToString(","))
                    .appendQueryParameter("created", idea.createdAtMillis.toString())
                    .appendQueryParameter("duration", idea.durationMillis.toString())
                    .build().toString()
                val channel = channels.openChannel(phone.id, path).await()
                // The channel stays open after sendFile (Google's instruction); the phone's
                // confirmation message is what lets the watch delete the idea.
                channels.sendFile(channel, Uri.fromFile(store.audioFile(idea.id))).await()
                prefs.edit { putLong("sentAt_${idea.id}", now) }
                Log.i(TAG, "sent ${idea.id} to ${phone.displayName}")
            } catch (e: Exception) {
                Log.w(TAG, "sending ${idea.id} failed", e)
                break
            }
        }
    }

    fun confirmed(context: Context, id: String) {
        IdeaStore(context).delete(id)
        context.getSharedPreferences("sync", Context.MODE_PRIVATE).edit { remove("sentAt_$id") }
        Log.i(TAG, "phone confirmed $id, removed from the watch")
    }
}
