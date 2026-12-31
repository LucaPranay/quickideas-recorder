package blog.lucapranay.quickideas

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class PhoneIdea(val id: String, val createdAtMillis: Long, val durationMillis: Long, val tags: List<String>)

/**
 * Where received ideas go on the phone. Each idea is written to the shared folder
 * `Documents/QuickIdeas` (recording + details file).
 * A copy of the details stays in the app's own folder for the list on screen.
 */
object PhoneIdeas {
    const val SHARED_FOLDER = "Documents/QuickIdeas"
    private const val TAG = "QuickIdeas"

    private val _changes = MutableStateFlow(0)
    /** Bumped whenever an idea arrives, so an open screen refreshes by itself. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun incomingDir(context: Context) = File(context.getExternalFilesDir(null), "Incoming").apply { mkdirs() }
    private fun indexDir(context: Context) = File(context.filesDir, "index").apply { mkdirs() }

    /** Called when a recording has fully arrived in [incomingDir] as `<id>.ogg`. */
    fun store(context: Context, audio: File, details: JSONObject) {
        val id = details.getString("id")
        val audioSaved = copyToShared(context, audio, "$id.ogg", "audio/ogg")
        val detailsFile = File(incomingDir(context), "$id.json").apply { writeText(details.toString(2)) }
        val detailsSaved = copyToShared(context, detailsFile, "$id.json", "application/json")
        File(indexDir(context), "$id.json").writeText(details.toString())
        if (audioSaved && detailsSaved) {
            audio.delete()
            detailsFile.delete()
        } else {
            Log.w(TAG, "$id kept in the app folder: the shared folder could not be written")
        }
        _changes.value++
    }

    fun all(context: Context): List<PhoneIdea> =
        indexDir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    val tags = o.getJSONArray("tags").let { a -> List(a.length()) { a.getString(it) } }
                    PhoneIdea(o.getString("id"), o.getLong("createdAtMillis"), o.getLong("durationMillis"), tags)
                }.getOrNull()
            }
            .sortedByDescending { it.createdAtMillis }

    /** Removes an idea from the phone: list entry, recording and details file. */
    fun delete(context: Context, id: String) {
        File(indexDir(context), "$id.json").delete()
        File(incomingDir(context), "$id.ogg").delete()
        File(incomingDir(context), "$id.json").delete()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        runCatching {
            context.contentResolver.delete(
                collection,
                "${MediaStore.MediaColumns.DISPLAY_NAME} IN (?, ?) AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf("$id.ogg", "$id.json", "$SHARED_FOLDER/"),
            )
        }.onFailure { Log.e(TAG, "could not delete $id from $SHARED_FOLDER", it) }
        _changes.value++
    }

    /** Where the recording can be played: the shared folder, or the app folder if writing there failed. */
    fun audioUri(context: Context, id: String): android.net.Uri? {
        val local = File(incomingDir(context), "$id.ogg")
        if (local.exists()) return android.net.Uri.fromFile(local)
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf("$id.ogg", "$SHARED_FOLDER/"),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) return android.content.ContentUris.withAppendedId(collection, cursor.getLong(0))
        }
        return null
    }

    private fun copyToShared(context: Context, source: File, name: String, mime: String): Boolean = try {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, SHARED_FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("no place given for $name")
        resolver.openOutputStream(uri)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        true
    } catch (e: Exception) {
        Log.e(TAG, "could not write $name to $SHARED_FOLDER", e)
        false
    }
}
