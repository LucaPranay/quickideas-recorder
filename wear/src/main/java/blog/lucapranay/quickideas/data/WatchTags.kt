package blog.lucapranay.quickideas.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/** The tag list as last received from the phone; the starting tags until then. */
object WatchTags {
    const val DATA_PATH = "/quickideas/tags"

    fun load(context: Context): List<String> =
        prefs(context).getString("tags", null)?.split("\n")?.filter { it.isNotBlank() } ?: DEFAULT_TAGS

    fun takeFrom(context: Context, item: DataItem) {
        if (item.uri.path != DATA_PATH) return
        val tags = DataMapItem.fromDataItem(item).dataMap.getStringArrayList("tags") ?: return
        prefs(context).edit { putString("tags", tags.joinToString("\n")) }
    }

    /** Picks up a list the phone changed while this app was not listening. */
    suspend fun refresh(context: Context) {
        val items = Wearable.getDataClient(context)
            .getDataItems(Uri.Builder().scheme("wear").path(DATA_PATH).build()).await()
        try {
            items.forEach { takeFrom(context, it) }
        } finally {
            items.release()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tags", Context.MODE_PRIVATE)
}
