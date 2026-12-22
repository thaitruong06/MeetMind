package com.team7.meetmind.presentation.folders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.usecase.meeting.CreateFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveFoldersUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveMeetingsUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import com.team7.meetmind.presentation.model.FolderUi
import com.team7.meetmind.presentation.model.MeetingUi
import com.team7.meetmind.presentation.model.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FoldersUiState(
    val isLoading: Boolean = true,
    val folders: List<FolderUi> = emptyList(),
    val selectedFolderId: String? = null,
    val filteredMeetings: List<MeetingUi> = emptyList(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val transientMessage: String? = null
) {
    val selectedFolder: FolderUi?
        get() = selectedFolderId?.let { id -> folders.firstOrNull { it.id == id } }
}

class FoldersViewModel(
    private val observeFolders: ObserveFoldersUseCase,
    private val observeMeetings: ObserveMeetingsUseCase,
    private val createFolderUseCase: CreateFolderUseCase,
    private val deleteFolderUseCase: DeleteFolderUseCase,
    private val deleteMeetingUseCase: DeleteMeetingUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(FoldersUiState())
    val uiState: StateFlow<FoldersUiState> = _uiState.asStateFlow()

    private val selectedFolderIdFlow = MutableStateFlow<String?>(null)
    private var observeJob: Job? = null

    init {
        startObserving()
    }

    fun refresh() = startObserving()

    fun selectFolder(folderId: String) {
        selectedFolderIdFlow.value = folderId
    }

    fun clearSelectedFolder() {
        selectedFolderIdFlow.value = null
    }

    fun createFolder(name: String, colorHex: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || _uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            createFolderUseCase(cleanName, colorHex)
                .onSuccess { folder ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = "Đã tạo thư mục \"${folder.name}\""
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun deleteFolder(folderId: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            deleteFolderUseCase(folderId)
                .onSuccess {
                    if (selectedFolderIdFlow.value == folderId) {
                        selectedFolderIdFlow.value = null
                    }
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = "Đã xóa thư mục"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun deleteMeeting(meetingId: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            deleteMeetingUseCase(meetingId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = "Đã xóa cuộc họp"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onTransientMessageShown() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    private fun startObserving() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.folders.isEmpty(), errorMessage = null) }
            combine(
                observeFolders(),
                observeMeetings(),
                selectedFolderIdFlow
            ) { folders, meetings, selectedId ->
                val effectiveId = if (selectedId != null && folders.any { it.id == selectedId }) {
                    selectedId
                } else {
                    if (selectedId != null) {
                        selectedFolderIdFlow.value = null
                    }
                    null
                }
                val filtered = if (effectiveId == null) {
                    emptyList()
                } else {
                    meetings.filter { it.folderId == effectiveId }.map { it.toUi() }
                }
                Triple(folders.map { it.toUi() }, effectiveId, filtered)
            }
                .catch { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
                .collect { (folderUis, effectiveId, filtered) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            folders = folderUis,
                            selectedFolderId = effectiveId,
                            filteredMeetings = filtered,
                            errorMessage = null
                        )
                    }
                }
        }
    }
}
