package blog.lucapranay.quickideas.record

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import blog.lucapranay.quickideas.AppScope
import blog.lucapranay.quickideas.data.IdeaStore
import blog.lucapranay.quickideas.data.WatchTags
import blog.lucapranay.quickideas.sync.PhoneSync
import kotlinx.coroutines.launch

/**
 * "Record idea": opening it by any route (Knock knock, double press, tile, app list) starts a
 * recording at once. After Stop: Keep or Discard, then the tags.
 */
class RecordActivity : ComponentActivity() {

    private var startPending = false
    private var choosingTags by mutableStateOf(false)

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) RecorderService.start(this) else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) onOpened()
        val app = applicationContext
        AppScope.launch { runCatching { WatchTags.refresh(app) } }
        setContent {
            val phase by RecorderService.phase.collectAsStateWithLifecycle()
            RecordScreens(
                phase = phase,
                choosingTags = choosingTags,
                tags = WatchTags.load(this),
                onPause = { RecorderService.pause(this) },
                onResume = { RecorderService.resume(this) },
                onStop = { RecorderService.stop(this) },
                onKeep = { choosingTags = true },
                onDiscard = ::discard,
                onTagsDone = ::keepWithTags,
                onClose = { RecorderService.acknowledgeFinished(); finish() },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        onOpened()
    }

    override fun onResume() {
        super.onResume()
        if (startPending) {
            startPending = false
            startIfAllowed()
        }
    }

    private fun onOpened() {
        when (val phase = RecorderService.phase.value) {
            is RecorderPhase.Recording -> Unit // back from the watch-face sign: just show it
            is RecorderPhase.Finished -> {
                // A new opening means a new idea; the undecided one is kept rather than lost.
                keep(phase.id, tags = emptyList())
                choosingTags = false
                startPending = true
            }
            else -> {
                RecorderService.acknowledgeFinished()
                choosingTags = false
                startPending = true
            }
        }
    }

    private fun startIfAllowed() {
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        if (mic == PackageManager.PERMISSION_GRANTED) {
            RecorderService.start(this)
        } else {
            askPermissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    private fun discard() {
        (RecorderService.phase.value as? RecorderPhase.Finished)?.let { IdeaStore(this).delete(it.id) }
        RecorderService.acknowledgeFinished()
        finish()
    }

    private fun keepWithTags(tags: List<String>) {
        (RecorderService.phase.value as? RecorderPhase.Finished)?.let { keep(it.id, tags) }
        finish()
    }

    private fun keep(id: String, tags: List<String>) {
        val store = IdeaStore(this)
        store.load(id)?.let { store.save(it.copy(tags = tags, ready = true)) }
        RecorderService.acknowledgeFinished()
        val app = applicationContext
        AppScope.launch { PhoneSync.sendPending(app) }
    }
}
