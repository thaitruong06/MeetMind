package com.team7.meetmind.domain.usecase.recordings

import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.repository.SavedRecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class ManageSavedRecordingsUseCase(private val repository: SavedRecordingRepository) {
    val playingMeetingId: StateFlow<String?> get() = repository.playingMeetingId
    fun observe() : Flow<List<SavedRecording>> = repository.observeRecordings()
    fun hasLocalAudio(id: String): Boolean = repository.hasLocalAudio(id)
    fun observeById(id: String): Flow<SavedRecording?> = repository.observeRecording(id)
    suspend fun save(result: RecordingResult) = repository.save(result)
    suspend fun rename(id: String, title: String) = repository.rename(id, title)
    suspend fun delete(id: String) = repository.delete(id)
    fun play(id: String) = repository.play(id)
    fun stopPlayback() = repository.stopPlayback()
}
