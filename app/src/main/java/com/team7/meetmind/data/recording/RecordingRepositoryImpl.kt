package com.team7.meetmind.data.recording

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.team7.meetmind.domain.model.RecordingSession
import com.team7.meetmind.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class RecordingRepositoryImpl(context: Context) : RecordingRepository {
    private val appContext = context.applicationContext
    override val session: StateFlow<RecordingSession> = RecordingSessionStore.state
    override fun start() {
        if (session.value.isRecording || session.value.isPaused) return
        val meetingId = UUID.randomUUID().toString()
        RecordingSessionStore.update { RecordingSession(meetingId = meetingId) }
        val intent = Intent(appContext, MicrophoneRecordingService::class.java).setAction(MicrophoneRecordingService.ACTION_START).putExtra(MicrophoneRecordingService.EXTRA_MEETING_ID, meetingId)
        ContextCompat.startForegroundService(appContext, intent)
    }
    override fun pauseOrResume() {
        val action = if (session.value.isPaused) MicrophoneRecordingService.ACTION_RESUME else MicrophoneRecordingService.ACTION_PAUSE
        appContext.startService(Intent(appContext, MicrophoneRecordingService::class.java).setAction(action))
    }
    override fun stop() { appContext.startService(Intent(appContext, MicrophoneRecordingService::class.java).setAction(MicrophoneRecordingService.ACTION_STOP)) }
    override fun consumeResult() {
        RecordingSessionStore.clearResult()
    }
}
