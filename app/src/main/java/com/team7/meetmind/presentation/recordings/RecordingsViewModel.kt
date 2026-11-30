package com.team7.meetmind.presentation.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.usecase.recordings.ManageSavedRecordingsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordingsUiState(
    val recordings: List<SavedRecording> = emptyList(),
    val isLoading: Boolean = true,
    val playingMeetingId: String? = null,
    val errorMessage: String? = null
)

class RecordingsViewModel(private val manageRecordings: ManageSavedRecordingsUseCase) : ViewModel() {
    private val _uiState = MutableStateFlow(RecordingsUiState())
    val uiState: StateFlow<RecordingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            launch { manageRecordings.playingMeetingId.collect { id -> _uiState.update { it.copy(playingMeetingId = id) } } }
            manageRecordings.observe()
                .catch { error -> _uiState.update { it.copy(isLoading = false, errorMessage = error.message ?: "Không tải được danh sách file ghi âm") } }
                .collect { records -> _uiState.update { it.copy(recordings = records, isLoading = false) } }
        }
    }

    fun togglePlayback(id: String) {
        if (_uiState.value.playingMeetingId == id) manageRecordings.stopPlayback() else manageRecordings.play(id)
    }

    fun rename(recording: SavedRecording, title: String) {
        viewModelScope.launch {
            runCatching { manageRecordings.rename(recording.meetingId, title) }
                .onFailure { error -> _uiState.update { it.copy(errorMessage = error.message ?: "Không đổi được tên bản ghi") } }
        }
    }

    fun delete(recording: SavedRecording) {
        viewModelScope.launch {
            runCatching { manageRecordings.delete(recording.meetingId) }
                .onFailure { error -> _uiState.update { it.copy(errorMessage = error.message ?: "Không xóa được bản ghi") } }
        }
    }

    fun onErrorShown() { _uiState.update { it.copy(errorMessage = null) } }
}
