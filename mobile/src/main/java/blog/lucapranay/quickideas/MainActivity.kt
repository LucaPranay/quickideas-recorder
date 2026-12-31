package blog.lucapranay.quickideas

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.json.JSONArray
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var playingId by mutableStateOf<String?>(null)
    private var player: MediaPlayer? = null

    private fun togglePlay(id: String) {
        val wasPlaying = playingId == id
        stopPlaying()
        if (wasPlaying) return
        val uri = PhoneIdeas.audioUri(this, id) ?: return
        player = MediaPlayer().apply {
            setDataSource(this@MainActivity, uri)
            setOnCompletionListener { stopPlaying() }
            prepare()
            start()
        }
        playingId = id
    }

    private fun stopPlaying() {
        player?.release()
        player = null
        playingId = null
    }

    override fun onStop() {
        stopPlaying()
        super.onStop()
    }

    private val askMicrophone = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) PhoneRecorderService.start(this)
    }

    private fun startRecordingIfAllowed() {
        stopPlaying()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            PhoneRecorderService.start(this)
        } else {
            askMicrophone.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    private fun discardRecording() {
        (PhoneRecorderService.phase.value as? PhoneRecPhase.Finished)?.let { PhoneRecorderService.audioFile(this, it.id).delete() }
        PhoneRecorderService.reset()
    }

    private fun keepRecording(tags: List<String>) {
        val done = PhoneRecorderService.phase.value as? PhoneRecPhase.Finished ?: return
        val details = JSONObject()
            .put("id", done.id)
            .put("tags", JSONArray(tags))
            .put("createdAtMillis", done.createdAt)
            .put("durationMillis", done.durationMillis)
            .put("source", "Phone")
        PhoneIdeas.store(this, PhoneRecorderService.audioFile(this, done.id), details)
        PhoneRecorderService.reset()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Follows the phone's light or dark setting, for the top bar too.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        moveEarlierIdeas()
        TagList.sendToWatch(this)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding()) {
                        var tab by remember { mutableIntStateOf(0) }
                        Text("Quick Ideas", fontSize = 24.sp, modifier = Modifier.padding(16.dp))
                        TabRow(selectedTabIndex = tab) {
                            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Ideas") })
                            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Tags") })
                        }
                        if (tab == 0) IdeasTab() else TagsTab()
                    }
                }
            }
        }
    }

    @Composable
    private fun IdeasTab() {
        val changes by PhoneIdeas.changes.collectAsState()
        val ideas = remember(changes) { PhoneIdeas.all(this) }
        val dateFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }
        var askDelete by remember { mutableStateOf<PhoneIdea?>(null) }
        askDelete?.let { idea ->
            AlertDialog(
                onDismissRequest = { askDelete = null },
                title = { Text("Delete the idea of ${dateFormat.format(Date(idea.createdAtMillis))}?") },
                text = { Text("It is removed from the phone, together with its recording.") },
                confirmButton = {
                    TextButton(onClick = {
                        if (playingId == idea.id) stopPlaying()
                        PhoneIdeas.delete(this, idea.id)
                        askDelete = null
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Cancel") } },
            )
        }
        val recPhase by PhoneRecorderService.phase.collectAsState()
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                RecordPanel(
                    phase = recPhase,
                    tags = TagList.load(this@MainActivity),
                    onRecord = ::startRecordingIfAllowed,
                    onPause = { PhoneRecorderService.pause(this@MainActivity) },
                    onResume = { PhoneRecorderService.resume(this@MainActivity) },
                    onStop = { PhoneRecorderService.stop(this@MainActivity) },
                    onDiscard = ::discardRecording,
                    onDone = ::keepRecording,
                    onClose = { PhoneRecorderService.reset() },
                )
            }
            item {
                Text(
                    "Ideas from the watch and from this phone go to the folder ${PhoneIdeas.SHARED_FOLDER}.",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            if (ideas.isEmpty()) item { Text("Nothing has arrived yet.") }
            items(ideas, key = { it.id }) { idea ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val seconds = idea.durationMillis / 1000
                        Text(
                            "${dateFormat.format(Date(idea.createdAtMillis))}   ·   %d:%02d".format(seconds / 60, seconds % 60),
                            fontSize = 16.sp,
                        )
                        Text(idea.tags.ifEmpty { listOf("no tags") }.joinToString(", "), fontSize = 14.sp)
                    }
                    FilledTonalButton(onClick = { togglePlay(idea.id) }) {
                        Text(if (playingId == idea.id) "Stop" else "Play")
                    }
                    TextButton(onClick = { askDelete = idea }) { Text("Delete") }
                }
                HorizontalDivider()
            }
        }
    }

    @Composable
    private fun TagsTab() {
        var tags by remember { mutableStateOf(TagList.load(this)) }
        var newTag by remember { mutableStateOf("") }
        var askRemove by remember { mutableStateOf<String?>(null) }
        fun update(list: List<String>) {
            tags = list
            TagList.save(this, list)
        }
        askRemove?.let { tag ->
            AlertDialog(
                onDismissRequest = { askRemove = null },
                title = { Text("Remove the tag \"$tag\"?") },
                text = { Text("Ideas already tagged with it keep the tag.") },
                confirmButton = { TextButton(onClick = { update(tags - tag); askRemove = null }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { askRemove = null }) { Text("Cancel") } },
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Text(
                    "The watch copies this list the next time it is connected to the phone.",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            items(tags.size) { index ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tags[index], fontSize = 17.sp, modifier = Modifier.weight(1f))
                    TextButton(enabled = index > 0, onClick = {
                        update(tags.toMutableList().apply { add(index - 1, removeAt(index)) })
                    }) { Text("Up") }
                    TextButton(onClick = { askRemove = tags[index] }) { Text("Remove") }
                }
                HorizontalDivider()
            }
            item {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTag,
                        // A comma would split the tag in two on its way from the watch.
                        onValueChange = { newTag = it.replace(",", "").replace("\n", "") },
                        label = { Text("New tag") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    Button(
                        enabled = newTag.isNotBlank() && newTag.trim() !in tags,
                        onClick = { update(tags + newTag.trim()); newTag = "" },
                    ) { Text("Add") }
                }
            }
        }
    }

    /** Ideas received by the first version sat in the app's own folder; move them to the shared one once. */
    private fun moveEarlierIdeas() {
        val oldDir = File(getExternalFilesDir(null), "Ideas")
        oldDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().forEach { json ->
            val audio = File(oldDir, json.name.removeSuffix(".json") + ".ogg")
            if (audio.exists()) {
                PhoneIdeas.store(this, audio, JSONObject(json.readText()))
                json.delete()
            }
        }
    }
}
