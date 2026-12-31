package blog.lucapranay.quickideas

import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Receives each idea from the watch, stores it (see [PhoneIdeas]) and confirms back so the
 * watch can delete its copy. The channel path carries the details:
 * /quickideas/rec/<id>?tags=a,b&created=…&duration=…
 */
class ReceiverService : WearableListenerService() {

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        val id = idOf(channel)
        Log.i(TAG, "receiving $id")
        val partial = File(PhoneIdeas.incomingDir(this), "$id.ogg.part")
        Wearable.getChannelClient(this).receiveFile(channel, Uri.fromFile(partial), false)
    }

    override fun onInputClosed(channel: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
        val id = idOf(channel)
        val partial = File(PhoneIdeas.incomingDir(this), "$id.ogg.part")
        if (closeReason != ChannelClient.ChannelCallback.CLOSE_REASON_NORMAL || !partial.exists()) {
            Log.w(TAG, "receiving $id failed ($closeReason/$appSpecificErrorCode)")
            partial.delete()
            return
        }
        val audio = File(PhoneIdeas.incomingDir(this), "$id.ogg")
        partial.renameTo(audio)
        val uri = Uri.parse(channel.path)
        val tags = uri.getQueryParameter("tags").orEmpty().split(",").filter { it.isNotBlank() }
        val details = JSONObject()
            .put("id", id)
            .put("tags", JSONArray(tags))
            .put("createdAtMillis", uri.getQueryParameter("created")?.toLongOrNull() ?: 0L)
            .put("durationMillis", uri.getQueryParameter("duration")?.toLongOrNull() ?: 0L)
            .put("source", "Watch")
        PhoneIdeas.store(this, audio, details)
        Log.i(TAG, "received $id with tags $tags")
        Wearable.getMessageClient(this).sendMessage(channel.nodeId, ACK_PATH, id.toByteArray())
        Wearable.getChannelClient(this).close(channel)
    }

    companion object {
        private const val TAG = "QuickIdeas"
        private const val ACK_PATH = "/quickideas/ack"

        private fun idOf(channel: ChannelClient.Channel) =
            Uri.parse(channel.path).lastPathSegment.orEmpty().replace(Regex("[^A-Za-z0-9_]"), "_")
    }
}
