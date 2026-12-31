package blog.lucapranay.quickideas.record

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import blog.lucapranay.quickideas.R
import blog.lucapranay.quickideas.data.Idea
import blog.lucapranay.quickideas.data.IdeaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface RecorderPhase {
    data object Idle : RecorderPhase

    /** [segmentStartedAt] is SystemClock.elapsedRealtime() of the last start or resume; 0 while paused. */
    data class Recording(val id: String, val earlierMillis: Long, val segmentStartedAt: Long) : RecorderPhase {
        val paused get() = segmentStartedAt == 0L
        fun elapsedMillis(now: Long) = earlierMillis + if (paused) 0 else now - segmentStartedAt
    }

    data class Finished(val id: String, val durationMillis: Long) : RecorderPhase
    data class Failed(val reason: String) : RecorderPhase
}

/**
 * Records in a microphone foreground service so the recording goes on with the screen off.
 * It must be started while the record screen is visible: Android does not
 * let an app start the microphone from the background.
 */
class RecorderService : Service() {

    companion object {
        private const val TAG = "QuickIdeas"
        private const val ACTION_START = "start"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_RESUME = "resume"
        private const val ACTION_STOP = "stop"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "recording"

        private val _phase = MutableStateFlow<RecorderPhase>(RecorderPhase.Idle)
        val phase: StateFlow<RecorderPhase> = _phase.asStateFlow()

        fun start(context: Context) = send(context, ACTION_START, foreground = true)
        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)
        fun stop(context: Context) = send(context, ACTION_STOP)

        /** Called by the record screen once the user has decided about a finished recording. */
        fun acknowledgeFinished() {
            if (_phase.value is RecorderPhase.Finished || _phase.value is RecorderPhase.Failed) {
                _phase.value = RecorderPhase.Idle
            }
        }

        private fun send(context: Context, action: String, foreground: Boolean = false) {
            val intent = Intent(context, RecorderService::class.java).setAction(action)
            if (foreground) context.startForegroundService(intent) else context.startService(intent)
        }
    }

    private var recorder: MediaRecorder? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var createdAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                // Must come first: Android allows only a few seconds after startForegroundService.
                goForeground()
                if (_phase.value !is RecorderPhase.Recording) startRecording()
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording() {
        createdAt = System.currentTimeMillis()
        val id = "idea_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(createdAt))
        val file = IdeaStore(this).audioFile(id)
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
        } catch (e: Exception) {
            Log.e(TAG, "could not start recording", e)
            recorder?.release()
            recorder = null
            file.delete()
            _phase.value = RecorderPhase.Failed("The microphone could not start")
            finishService()
            return
        }
        // Saved now, not only at Stop, so a recording cut short by a crash is still listed and sent.
        IdeaStore(this).save(Idea(id, createdAt, durationMillis = 0, tags = emptyList(), ready = false))
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QuickIdeas:recording")
            .apply { acquire(60 * 60 * 1000L) }
        _phase.value = RecorderPhase.Recording(id, earlierMillis = 0, segmentStartedAt = SystemClock.elapsedRealtime())
        buzz()
    }

    private fun pauseRecording() {
        val current = _phase.value as? RecorderPhase.Recording ?: return
        if (current.paused) return
        recorder?.pause()
        _phase.value = current.copy(
            earlierMillis = current.elapsedMillis(SystemClock.elapsedRealtime()),
            segmentStartedAt = 0L,
        )
    }

    private fun resumeRecording() {
        val current = _phase.value as? RecorderPhase.Recording ?: return
        if (!current.paused) return
        recorder?.resume()
        _phase.value = current.copy(segmentStartedAt = SystemClock.elapsedRealtime())
        buzz()
    }

    private fun stopRecording() {
        val current = _phase.value as? RecorderPhase.Recording ?: return finishService()
        val duration = current.elapsedMillis(SystemClock.elapsedRealtime())
        val store = IdeaStore(this)
        val stoppedCleanly = try {
            recorder?.stop()
            true
        } catch (e: RuntimeException) {
            // MediaRecorder throws when stopped before any sound was written (a very short tap).
            Log.w(TAG, "stop failed, recording too short", e)
            false
        }
        recorder?.release()
        recorder = null
        if (stoppedCleanly) {
            store.save(Idea(current.id, createdAt, duration, tags = emptyList(), ready = false))
            _phase.value = RecorderPhase.Finished(current.id, duration)
        } else {
            store.delete(current.id)
            _phase.value = RecorderPhase.Failed("Too short, nothing was saved")
        }
        finishService()
    }

    private fun finishService() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Recording", NotificationManager.IMPORTANCE_LOW))
        val openRecorder = PendingIntent.getActivity(
            this, 0, Intent(this, RecordActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_record)
            .setContentTitle("Recording idea")
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openRecorder)
            .setOngoing(true)
        // Shows a small "recording" sign on the watch face; a tap returns to the record screen.
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_record)
            .setTouchIntent(openRecorder)
            .setStatus(Status.Builder().addTemplate("Recording").build())
            .build()
            .apply(applicationContext)
        startForeground(NOTIFICATION_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    }

    private fun buzz() {
        (getSystemService(VIBRATOR_SERVICE) as Vibrator)
            .vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onDestroy() {
        // The system stopped us mid-recording: keep what was recorded rather than lose the idea.
        if (_phase.value is RecorderPhase.Recording) stopRecording()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}
