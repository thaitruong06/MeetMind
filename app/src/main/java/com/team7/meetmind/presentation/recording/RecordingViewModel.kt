package com.team7.meetmind.presentation.recording

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.repository.RecordingRepository
import com.team7.meetmind.domain.usecase.recordings.ManageSavedRecordingsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordingUiState(
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val isRecording: Boolean = false,
    val amplitudes: List<Float> = emptyList(),
    val errorMessage: String? = null,
    val result: RecordingResult? = null,
    val isSavingMetadata: Boolean = false
)

class RecordingViewModel(
    private val recordingRepository: RecordingRepository,
    private val manageSavedRecordings: ManageSavedRecordingsUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(RecordingUiState())
    val uiState: StateFlow<RecordingUiState> = _uiState.asStateFlow()

    private var handledResultId: String? = null

    init {
        viewModelScope.launch {
            recordingRepository.session.collect { session ->
                val completedResult = session.result?.takeIf { it.meetingId != handledResultId }
                _uiState.update { state ->
                    state.copy(
                        elapsedSeconds = session.elapsedSeconds,
                        isPaused = session.isPaused,
                        isRecording = session.isRecording,
                        amplitudes = session.amplitudes,
                        errorMessage = if (session.isRecording) {
                            session.errorMessage
                        } else {
                            session.errorMessage ?: state.errorMessage
                        },
                        isSavingMetadata = completedResult != null || state.isSavingMetadata
                    )
                }
                if (completedResult != null) {
                    handledResultId = completedResult.meetingId
                    recordingRepository.consumeResult()
                    runCatching { manageSavedRecordings.save(completedResult) }
                        .onSuccess {
                            _uiState.update { it.copy(result = completedResult, isSavingMetadata = false) }
                        }
                        .onFailure { e ->
                            _uiState.update {
                                it.copy(
                                    isSavingMetadata = false,
                                    errorMessage = e.message ?: "Không lưu được thông tin bản ghi"
                                )
                            }
                        }
                }
            }
        }
    }

    fun startRecording() {
        runCatching { recordingRepository.start() }
            .onFailure { error -> _uiState.update { it.copy(errorMessage = error.localizedMessage ?: "Không thể khởi động dịch vụ ghi âm") } }
    }

    fun onPermissionDenied() { _uiState.update { it.copy(errorMessage = "Cần cấp quyền microphone để ghi âm") } }
    fun onTogglePause() { if (_uiState.value.isRecording) recordingRepository.pauseOrResume() }
    fun onStop() { recordingRepository.stop() }
    fun onResultHandled() {
        recordingRepository.consumeResult()
        _uiState.update { it.copy(result = null) }
    }
}
