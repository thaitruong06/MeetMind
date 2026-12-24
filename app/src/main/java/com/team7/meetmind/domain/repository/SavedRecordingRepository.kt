package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.model.SavedRecording
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SavedRecordingRepository {
    val playingMeetingId: StateFlow<String?>
    fun observeRecordings(): Flow<List<SavedRecording>>
    fun hasLocalAudio(meetingId: String): Boolean
    fun observeRecording(meetingId: String): Flow<SavedRecording?>
    suspend fun save(result: RecordingResult)
    suspend fun rename(meetingId: String, title: String)
    suspend fun delete(meetingId: String)
    fun deleteLocalAudio(meetingId: String)
    fun play(meetingId: String)
    fun stopPlayback()
}
