package blog.lucapranay.quickideas.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Ideas live in the app's private folder as `<id>.ogg` plus `<id>.json` (date, length, tags).
 * They stay there until the phone confirms it has the recording.
 */
class IdeaStore(context: Context) {

    private val dir = File(context.filesDir, "ideas").apply { mkdirs() }

    fun audioFile(id: String) = File(dir, "$id.ogg")
    private fun metaFile(id: String) = File(dir, "$id.json")

    fun save(idea: Idea) {
        val json = JSONObject()
            .put("id", idea.id)
            .put("createdAtMillis", idea.createdAtMillis)
            .put("durationMillis", idea.durationMillis)
            .put("tags", JSONArray(idea.tags))
            .put("ready", idea.ready)
        val tmp = File(dir, "${idea.id}.json.tmp")
        tmp.writeText(json.toString())
        tmp.renameTo(metaFile(idea.id))
    }

    fun load(id: String): Idea? = metaFile(id).takeIf { it.exists() }?.let { parse(it.readText()) }

    fun all(): List<Idea> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { parse(it.readText()) }.getOrNull() }
            .filter { audioFile(it.id).exists() }
            .sortedByDescending { it.createdAtMillis }

    fun delete(id: String) {
        audioFile(id).delete()
        metaFile(id).delete()
    }

    private fun parse(text: String): Idea {
        val o = JSONObject(text)
        val tags = o.getJSONArray("tags").let { a -> List(a.length()) { a.getString(it) } }
        return Idea(
            id = o.getString("id"),
            createdAtMillis = o.getLong("createdAtMillis"),
            durationMillis = o.getLong("durationMillis"),
            tags = tags,
            ready = o.getBoolean("ready"),
        )
    }
}
