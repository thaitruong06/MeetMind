package com.team7.meetmind.data.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.team7.meetmind.MainActivity
import com.team7.meetmind.R
import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.model.RecordingSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.log10

class MicrophoneRecordingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recorder: MediaRecorder? = null
    private var ticker: Job? = null
    private var outputFile: File? = null
    private var activeMeetingId: String? = null
    private var accumulatedMs = 0L
    private var segmentStartedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(intent.getStringExtra(EXTRA_MEETING_ID))
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(meetingId: String?) {
        if (recorder != null) return
        if (meetingId.isNullOrBlank()) { fail("Không tạo được mã cuộc họp để lưu bản ghi"); return }
        try {
            activeMeetingId = meetingId
            val startedAtMillis = System.currentTimeMillis()
            RecordingSessionStore.update { it.copy(meetingId = meetingId, startedAtMillis = startedAtMillis) }
            val directory = File(filesDir, "recordings").apply { if (!exists() && !mkdirs()) error("Không tạo được thư mục ghi âm") }
            outputFile = File(directory, "$meetingId.m4a")
            startAsForeground()
            val mediaRecorder = newMediaRecorder()
            recorder = mediaRecorder
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioChannels(1)
            mediaRecorder.setAudioSamplingRate(16_000)
            mediaRecorder.setAudioEncodingBitRate(48_000)
            mediaRecorder.setOutputFile(outputFile!!.absolutePath)
            mediaRecorder.setOnErrorListener { _, _, _ -> fail("Lỗi khi ghi âm microphone") }
            mediaRecorder.prepare()
            mediaRecorder.start()
            segmentStartedAt = SystemClock.elapsedRealtime()
            RecordingSessionStore.update { it.copy(isRecording = true, isPaused = false, errorMessage = null) }
            startTicker()
        } catch (error: Exception) {
            fail(error.localizedMessage ?: "Không thể bắt đầu ghi âm")
        }
    }

    private fun pauseRecording() {
        try {
            recorder?.pause() ?: return
            accumulatedMs += SystemClock.elapsedRealtime() - segmentStartedAt
            RecordingSessionStore.update { it.copy(isPaused = true) }
            updateNotification("Đã tạm dừng ghi âm")
        } catch (error: Exception) { fail(error.localizedMessage ?: "Không thể tạm dừng ghi âm") }
    }

    private fun resumeRecording() {
        try {
            recorder?.resume() ?: return
            segmentStartedAt = SystemClock.elapsedRealtime()
            RecordingSessionStore.update { it.copy(isPaused = false) }
            updateNotification("Đang ghi âm cuộc họp")
        } catch (error: Exception) { fail(error.localizedMessage ?: "Không thể tiếp tục ghi âm") }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = serviceScope.launch {
            val samples = ArrayDeque<Float>()
            while (isActive && recorder != null) {
                val state = RecordingSessionStore.state.value
                if (!state.isPaused) {
                    val amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val db = if (amplitude <= 0) -60f else (20f * log10(amplitude / 32767f)).coerceAtLeast(-60f)
                    samples.addLast(((db + 60f) / 60f).coerceIn(0f, 1f))
                    while (samples.size > 34) samples.removeFirst()
                    val elapsed = ((accumulatedMs + SystemClock.elapsedRealtime() - segmentStartedAt) / 1000).toInt()
                    RecordingSessionStore.update { it.copy(elapsedSeconds = elapsed, amplitudes = samples.toList()) }
                }
                delay(100)
            }
        }
    }

    private fun stopRecording() {
        ticker?.cancel(); ticker = null
        val active = recorder
        if (active == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return }
        val elapsed = ((accumulatedMs + if (RecordingSessionStore.state.value.isPaused) 0 else SystemClock.elapsedRealtime() - segmentStartedAt) / 1000).toInt()
        val file = outputFile
        try {
            active.stop()
            active.reset()
            active.release()
            recorder = null
            if (file == null || !file.exists() || file.length() == 0L) error("Bản ghi âm không có dữ liệu")
            val meetingId = activeMeetingId ?: error("Thiếu mã cuộc họp")
            RecordingSessionStore.update { it.copy(isRecording = false, isPaused = false, elapsedSeconds = elapsed, result = RecordingResult(meetingId, file.name, file.absolutePath, elapsed, file.length(), it.startedAtMillis), amplitudes = emptyList()) }
        } catch (error: Exception) {
            runCatching { active.reset(); active.release() }
            recorder = null
            RecordingSessionStore.update { it.copy(isRecording = false, isPaused = false, errorMessage = error.localizedMessage ?: "Không thể hoàn tất bản ghi") }
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun fail(message: String) {
        ticker?.cancel(); ticker = null
        recorder?.let { runCatching { it.reset(); it.release() } }
        recorder = null
        outputFile?.takeIf { !it.exists() || it.length() == 0L }?.delete()
        RecordingSessionStore.update { it.copy(isRecording = false, isPaused = false, errorMessage = message) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Ghi âm cuộc họp", NotificationManager.IMPORTANCE_LOW))
        val notification = buildNotification("Đang ghi âm cuộc họp")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(NOTIFICATION_ID, notification)
    }

    @Suppress("DEPRECATION")
    private fun newMediaRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        ticker?.cancel()
        recorder?.let { runCatching { it.reset(); it.release() } }
        recorder = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.team7.meetmind.recording.START"
        const val ACTION_PAUSE = "com.team7.meetmind.recording.PAUSE"
        const val ACTION_RESUME = "com.team7.meetmind.recording.RESUME"
        const val ACTION_STOP = "com.team7.meetmind.recording.STOP"
        const val EXTRA_MEETING_ID = "meeting_id"
        private const val CHANNEL_ID = "microphone_recording"
        private const val NOTIFICATION_ID = 2401
    }
}
