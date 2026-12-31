package blog.lucapranay.quickideas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface PhoneRecPhase {
    data object Idle : PhoneRecPhase

    /** [segmentStartedAt] is SystemClock.elapsedRealtime() of the last start or resume; 0 while paused. */
    data class Recording(val id: String, val createdAt: Long, val earlierMillis: Long, val segmentStartedAt: Long) : PhoneRecPhase {
        val paused get() = segmentStartedAt == 0L
        fun elapsedMillis(now: Long) = earlierMillis + if (paused) 0 else now - segmentStartedAt
    }

    data class Finished(val id: String, val createdAt: Long, val durationMillis: Long) : PhoneRecPhase
    data class Failed(val reason: String) : PhoneRecPhase
}

/**
 * Records an idea on the phone.
 * A microphone foreground service, like the watch, so the recording goes on with the screen off.
 */
class PhoneRecorderService : Service() {

    companion object {
        private const val TAG = "QuickIdeas"
        private const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "recording"

        private val _phase = MutableStateFlow<PhoneRecPhase>(PhoneRecPhase.Idle)
        val phase: StateFlow<PhoneRecPhase> = _phase.asStateFlow()

        fun audioFile(context: Context, id: String) = File(PhoneIdeas.incomingDir(context), "$id.ogg")

        fun start(context: Context) = send(context, "start", foreground = true)
        fun pause(context: Context) = send(context, "pause")
        fun resume(context: Context) = send(context, "resume")
        fun stop(context: Context) = send(context, "stop")

        fun reset() {
            if (_phase.value !is PhoneRecPhase.Recording) _phase.value = PhoneRecPhase.Idle
        }

        private fun send(context: Context, action: String, foreground: Boolean = false) {
            val intent = Intent(context, PhoneRecorderService::class.java).setAction(action)
            if (foreground) context.startForegroundService(intent) else context.startService(intent)
        }
    }

    private var recorder: MediaRecorder? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "start" -> {
                goForeground()
                if (_phase.value !is PhoneRecPhase.Recording) startRecording()
            }
            "pause" -> (_phase.value as? PhoneRecPhase.Recording)?.takeIf { !it.paused }?.let {
                recorder?.pause()
                _phase.value = it.copy(earlierMillis = it.elapsedMillis(SystemClock.elapsedRealtime()), segmentStartedAt = 0L)
            }
            "resume" -> (_phase.value as? PhoneRecPhase.Recording)?.takeIf { it.paused }?.let {
                recorder?.resume()
                _phase.value = it.copy(segmentStartedAt = SystemClock.elapsedRealtime())
            }
            "stop" -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording() {
        val createdAt = System.currentTimeMillis()
        // "_p" keeps phone and watch ideas apart even when made in the same second.
        val id = "idea_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(createdAt)) + "_p"
        val file = audioFile(this, id)
        try {
            recorder = MediaRecorder(this).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.OGG)
                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                setAudioChannels(1)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(24_000)
                setOutputFile(file)
                prepare()
                start()
            }
            _phase.value = PhoneRecPhase.Recording(id, createdAt, 0, SystemClock.elapsedRealtime())
        } catch (e: Exception) {
            Log.e(TAG, "could not start recording", e)
            recorder?.release()
            recorder = null
            file.delete()
            _phase.value = PhoneRecPhase.Failed("The microphone could not start")
            finishService()
        }
    }

    private fun stopRecording() {
        val current = _phase.value as? PhoneRecPhase.Recording ?: return finishService()
        val duration = current.elapsedMillis(SystemClock.elapsedRealtime())
        val clean = try {
            recorder?.stop()
            true
        } catch (e: RuntimeException) {
            // Thrown when stopped before any sound was written (a very short tap).
            false
        }
        recorder?.release()
        recorder = null
        _phase.value = if (clean) {
            PhoneRecPhase.Finished(current.id, current.createdAt, duration)
        } else {
            audioFile(this, current.id).delete()
            PhoneRecPhase.Failed("Too short, nothing was saved")
        }
        finishService()
    }

    private fun finishService() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL_ID, "Recording", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_receiver)
            .setContentTitle("Recording idea")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    }

    override fun onDestroy() {
        if (_phase.value is PhoneRecPhase.Recording) stopRecording()
        super.onDestroy()
    }
}
