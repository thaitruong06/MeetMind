package com.team7.meetmind.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.usecase.meeting.ObserveFoldersUseCase
import com.team7.meetmind.domain.usecase.meeting.SearchMeetingsUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import com.team7.meetmind.presentation.model.FolderUi
import com.team7.meetmind.presentation.model.MeetingUi
import com.team7.meetmind.presentation.model.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val folders: List<FolderUi> = emptyList(),
    val selectedFolderId: String? = null,
    val onlyPendingActions: Boolean = false,
    val isLoading: Boolean = true,
    val results: List<MeetingUi> = emptyList(),
    val errorMessage: String? = null
)

class SearchViewModel(
    private val searchMeetings: SearchMeetingsUseCase,
    private val observeFolders: ObserveFoldersUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            observeFolders()
                .catch { /* giữ danh sách thư mục hiện tại nếu lỗi nhẹ */ }
                .collect { folders ->
                    val folderUis = folders.map { it.toUi() }
                    val currentSelected = _uiState.value.selectedFolderId
                    val selectionRemoved = currentSelected != null && folderUis.none { it.id == currentSelected }
                    _uiState.update { state ->
                        state.copy(
                            folders = folderUis,
                            selectedFolderId = if (selectionRemoved) null else state.selectedFolderId
                        )
                    }
                    if (selectionRemoved) {
                        search(delayMillis = 0)
                    }
                }
        }
        search(delayMillis = 0)
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        search(delayMillis = DEBOUNCE_MILLIS)
    }

    fun onFolderFilterToggle(folderId: String?) {
        val next = if (_uiState.value.selectedFolderId == folderId) null else folderId
        _uiState.update { it.copy(selectedFolderId = next) }
        search(delayMillis = 0)
    }

    fun onPendingFilterToggle() {
        _uiState.update { it.copy(onlyPendingActions = !it.onlyPendingActions) }
        search(delayMillis = 0)
    }

    fun retry() = search(delayMillis = 0)

    private fun search(delayMillis: Long) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (delayMillis > 0) delay(delayMillis) // chờ người dùng gõ xong, tránh gọi liên tục
            val state = _uiState.value
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            searchMeetings(
                query = state.query,
                folderId = state.selectedFolderId,
                onlyPendingActions = state.onlyPendingActions
            )
                .onSuccess { meetings ->
                    _uiState.update { it.copy(isLoading = false, results = meetings.map { m -> m.toUi() }) }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
        }
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 300L
    }
}
