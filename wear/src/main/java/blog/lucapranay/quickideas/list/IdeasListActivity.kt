package blog.lucapranay.quickideas.list

import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import blog.lucapranay.quickideas.AppScope
import blog.lucapranay.quickideas.data.Idea
import blog.lucapranay.quickideas.data.IdeaStore
import blog.lucapranay.quickideas.record.RecordActivity
import blog.lucapranay.quickideas.record.formatDuration
import blog.lucapranay.quickideas.sync.PhoneSync
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Ideas list": a very small record button on top, the ideas still on the watch below; tap one to hear it. */
class IdeasListActivity : ComponentActivity() {

    private var ideas by mutableStateOf<List<Idea>>(emptyList())
    private var playingId by mutableStateOf<String?>(null)
    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AppScaffold {
                    val listState = rememberScalingLazyListState()
                    ScreenScaffold(scrollState = listState) {
                        ScalingLazyColumn(state = listState, modifier = Modifier) {
                            item {
                                Button(
                                    onClick = { startActivity(Intent(this@IdeasListActivity, RecordActivity::class.java)) },
                                    modifier = Modifier.size(40.dp),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935), contentColor = Color.White),
                                ) { Text("●", fontSize = 16.sp) }
                            }
                            if (ideas.isEmpty()) {
                                item {
                                    Text(
                                        "No ideas waiting on the watch",
                                        color = Color.LightGray,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            items(ideas.size) { index ->
                                val idea = ideas[index]
                                Button(
                                    onClick = { togglePlay(idea) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = {
                                        Text(
                                            (if (playingId == idea.id) "▶ " else "") +
                                                SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(idea.createdAtMillis)),
                                        )
                                    },
                                    secondaryLabel = {
                                        Text(
                                            formatDuration(idea.durationMillis) + " · " +
                                                idea.tags.ifEmpty { listOf("no tags") }.joinToString(", "),
                                            fontSize = 11.sp,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ideas = IdeaStore(this).all()
        val app = applicationContext
        AppScope.launch { PhoneSync.sendPending(app) }
    }

    private fun togglePlay(idea: Idea) {
        val wasPlaying = playingId == idea.id
        stopPlaying()
        if (wasPlaying) return
        player = MediaPlayer().apply {
            setDataSource(IdeaStore(this@IdeasListActivity).audioFile(idea.id).absolutePath)
            setOnCompletionListener { stopPlaying() }
            prepare()
            start()
        }
        playingId = idea.id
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
}
