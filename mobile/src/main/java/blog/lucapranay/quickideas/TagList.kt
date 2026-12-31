package blog.lucapranay.quickideas

import android.content.Context
import androidx.core.content.edit
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable

/**
 * The tag list, edited on the phone. Every change is handed to the watch link as a
 * small data item; the watch copies it the next time the two are connected.
 */
object TagList {
    const val DATA_PATH = "/quickideas/tags"
    private val DEFAULT = listOf("Family & Home", "Ideas", "Journal", "Work", "Reminders", "Tasks")

    fun load(context: Context): List<String> =
        prefs(context).getString("tags", null)?.split("\n")?.filter { it.isNotBlank() } ?: DEFAULT

    fun save(context: Context, tags: List<String>) {
        prefs(context).edit { putString("tags", tags.joinToString("\n")) }
        sendToWatch(context, tags)
    }

    fun sendToWatch(context: Context, tags: List<String> = load(context)) {
        val request = PutDataMapRequest.create(DATA_PATH).apply {
            dataMap.putStringArrayList("tags", ArrayList(tags))
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(context).putDataItem(request)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tags", Context.MODE_PRIVATE)
}
