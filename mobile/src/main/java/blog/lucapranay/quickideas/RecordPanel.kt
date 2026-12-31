package blog.lucapranay.quickideas

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val RecordRed = Color(0xFFE53935)

/** The phone's own recording: Record, then Pause/Go on and Stop, then Keep or Discard, then tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordPanel(
    phase: PhoneRecPhase,
    tags: List<String>,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onDone: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    var choosingTags by remember(phase) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (phase) {
            PhoneRecPhase.Idle -> Button(
                onClick = onRecord,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RecordRed, contentColor = Color.White),
            ) { Text("●  Record an idea", fontSize = 20.sp) }

            is PhoneRecPhase.Recording -> {
                var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
                LaunchedEffect(phase) {
                    while (!phase.paused) {
                        now = SystemClock.elapsedRealtime()
                        delay(250)
                    }
                }
                Text(if (phase.paused) "Paused" else "● Recording", color = if (phase.paused) Color.Gray else RecordRed, fontSize = 18.sp)
                Text(clock(phase.elapsedMillis(now)), fontSize = 44.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = if (phase.paused) onResume else onPause, modifier = Modifier.size(140.dp, 56.dp)) {
                        Text(if (phase.paused) "Go on" else "Pause", fontSize = 18.sp)
                    }
                    Button(
                        onClick = onStop,
                        modifier = Modifier.size(140.dp, 56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RecordRed, contentColor = Color.White),
                    ) { Text("Stop", fontSize = 18.sp) }
                }
            }

            is PhoneRecPhase.Finished -> if (!choosingTags) {
                Text("Keep this idea?", fontSize = 20.sp)
                Text(clock(phase.durationMillis), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { choosingTags = true }, modifier = Modifier.size(140.dp, 56.dp)) { Text("Keep", fontSize = 18.sp) }
                    OutlinedButton(onClick = onDiscard, modifier = Modifier.size(140.dp, 56.dp)) { Text("Discard", fontSize = 18.sp) }
                }
            } else {
                val chosen = remember { mutableStateListOf<String>() }
                Button(onClick = { onDone(tags.filter { it in chosen }) }) { Text("Done") }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tag in chosen,
                            onClick = { if (tag in chosen) chosen.remove(tag) else chosen.add(tag) },
                            label = { Text(tag, fontSize = 16.sp) },
                        )
                    }
                }
            }

            is PhoneRecPhase.Failed -> {
                Text(phase.reason, fontSize = 16.sp)
                OutlinedButton(onClick = onClose) { Text("Close") }
            }
        }
    }
}

private fun clock(millis: Long): String {
    val s = millis / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
