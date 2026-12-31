package blog.lucapranay.quickideas.record

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay

private val RecordRed = Color(0xFFE53935)

@Composable
fun RecordScreens(
    phase: RecorderPhase,
    choosingTags: Boolean,
    tags: List<String>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onKeep: () -> Unit,
    onDiscard: () -> Unit,
    onTagsDone: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    MaterialTheme {
        AppScaffold {
            when (phase) {
                is RecorderPhase.Recording -> RecordingScreen(phase, onPause, onResume, onStop)
                is RecorderPhase.Finished ->
                    if (choosingTags) TagsScreen(tags, onTagsDone) else KeepScreen(phase.durationMillis, onKeep, onDiscard)
                is RecorderPhase.Failed -> MessageScreen(phase.reason, onClose)
                RecorderPhase.Idle -> MessageScreen("Starting…", onClose = null)
            }
        }
    }
}

@Composable
private fun RecordingScreen(state: RecorderPhase.Recording, onPause: () -> Unit, onResume: () -> Unit, onStop: () -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state) {
        while (!state.paused) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    ScreenScaffold {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (state.paused) "Paused" else "● Recording",
                color = if (state.paused) Color.LightGray else RecordRed,
                fontSize = 16.sp,
            )
            Text(formatDuration(state.elapsedMillis(now)), fontSize = 34.sp, color = Color.White)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = if (state.paused) onResume else onPause,
                    modifier = Modifier.size(width = 78.dp, height = 52.dp),
                ) {
                    Text(if (state.paused) "Go on" else "Pause", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onStop,
                    modifier = Modifier.size(width = 78.dp, height = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RecordRed, contentColor = Color.White),
                ) {
                    Text("Stop", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun KeepScreen(durationMillis: Long, onKeep: () -> Unit, onDiscard: () -> Unit) {
    ScreenScaffold {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Keep this idea?", fontSize = 16.sp, color = Color.White)
            Text(formatDuration(durationMillis), fontSize = 13.sp, color = Color.LightGray)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onKeep, modifier = Modifier.fillMaxWidth()) {
                Text("Keep", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onDiscard,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF424242), contentColor = Color.White),
            ) {
                Text("Discard", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun TagsScreen(tags: List<String>, onDone: (List<String>) -> Unit) {
    val chosen = remember { mutableStateListOf<String>() }
    val listState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item {
                Button(
                    onClick = { onDone(tags.filter { it in chosen }) },
                    modifier = Modifier.size(width = 84.dp, height = 40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
                ) {
                    Text("Done", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 14.sp)
                }
            }
            items(tags.size) { index ->
                val tag = tags[index]
                CheckboxButton(
                    checked = tag in chosen,
                    onCheckedChange = { on -> if (on) chosen.add(tag) else chosen.remove(tag) },
                    label = { Text(tag) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = { onDone(tags.filter { it in chosen }) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
                ) {
                    Text("Done", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun MessageScreen(text: String, onClose: (() -> Unit)?) {
    ScreenScaffold {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, textAlign = TextAlign.Center, color = Color.White)
                if (onClose != null) {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onClose) { Text("Close") }
                }
            }
        }
    }
}

fun formatDuration(millis: Long): String {
    val seconds = millis / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
