package com.team7.meetmind.presentation.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.usecase.meeting.AnalysisStage
import com.team7.meetmind.domain.usecase.meeting.AnalyzeRecordingUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteMeetingUseCase
import com.team7.meetmind.domain.usecase.recordings.ManageSavedRecordingsUseCase
import com.team7.meetmind.presentation.common.toUserMessage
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
    val analyzingMeetingId: String? = null,
    val analysisStageMessage: String? = null,
    val analyzedMeetingId: String? = null,
    val errorMessage: String? = null
)

class RecordingsViewModel(
    private val manageRecordings: ManageSavedRecordingsUseCase,
    private val analyzeRecording: AnalyzeRecordingUseCase,
    private val deleteMeeting: DeleteMeetingUseCase
) : ViewModel() {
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

    fun deleteAudioOnly(recording: SavedRecording) {
        viewModelScope.launch {
            runCatching { manageRecordings.delete(recording.meetingId) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Không xóa được file ghi âm") }
                }
        }
    }

    fun deleteEntireMeeting(recording: SavedRecording) {
        viewModelScope.launch {
            deleteMeeting(recording.meetingId)
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.toUserMessage()) }
                }
        }
    }

    fun analyze(recording: SavedRecording) {
        if (!recording.hasLocalAudio) {
            _uiState.update {
                it.copy(errorMessage = "File âm thanh đang lưu trên thiết bị khác, không thể phân tích trên máy này")
            }
            return
        }
        if (_uiState.value.analyzingMeetingId != null) return
        if (_uiState.value.playingMeetingId == recording.meetingId) {
            manageRecordings.stopPlayback()
        }
        _uiState.update {
            it.copy(
                analyzingMeetingId = recording.meetingId,
                analysisStageMessage = "Đang chuẩn bị phân tích...",
                errorMessage = null
            )
        }
        viewModelScope.launch {
            analyzeRecording(recording) { stage ->
                val message = when (stage) {
                    AnalysisStage.TRANSCRIBING -> "Đang chuyển giọng nói sang văn bản..."
                    AnalysisStage.ANALYZING -> "AI đang tóm tắt & lên kế hoạch lịch..."
                    AnalysisStage.SAVING -> "Đang lưu kết quả cuộc họp..."
                }
                _uiState.update { it.copy(analysisStageMessage = message) }
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        analyzingMeetingId = null,
                        analysisStageMessage = null,
                        analyzedMeetingId = recording.meetingId
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        analyzingMeetingId = null,
                        analysisStageMessage = null,
                        errorMessage = error.message ?: "Không phân tích được bản ghi âm"
                    )
                }
            }
        }
    }

    fun onAnalyzedNavigationHandled() {
        _uiState.update { it.copy(analyzedMeetingId = null) }
    }

    fun onErrorShown() { _uiState.update { it.copy(errorMessage = null) } }

    override fun onCleared() {
        if (_uiState.value.playingMeetingId != null) {
            manageRecordings.stopPlayback()
        }
        super.onCleared()
    }
}
