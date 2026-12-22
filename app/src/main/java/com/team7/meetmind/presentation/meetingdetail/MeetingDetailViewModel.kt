package com.team7.meetmind.presentation.meetingdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.usecase.calendar.AddEventsToDeviceCalendarUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveMeetingDetailUseCase
import com.team7.meetmind.domain.usecase.meeting.SetActionItemDoneUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import com.team7.meetmind.presentation.model.MeetingDetailUi
import com.team7.meetmind.presentation.model.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MeetingDetailUiState(
    val isLoading: Boolean = true,
    val detail: MeetingDetailUi? = null,
    val isSyncingCalendar: Boolean = false,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val errorMessage: String? = null,
    /** Lỗi nhẹ (vd. đổi trạng thái việc thất bại) hiện bằng snackbar, không thay cả màn hình. */
    val transientMessage: String? = null
)

class MeetingDetailViewModel(
    private val meetingId: String,
    private val observeMeetingDetail: ObserveMeetingDetailUseCase,
    private val setActionItemDone: SetActionItemDoneUseCase,
    private val addEventsToDeviceCalendar: AddEventsToDeviceCalendarUseCase,
    private val deleteMeetingUseCase: DeleteMeetingUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeetingDetailUiState())
    val uiState: StateFlow<MeetingDetailUiState> = _uiState.asStateFlow()

    private var domainSuggestedEvents: List<CalendarEvent> = emptyList()
    private var observeJob: Job? = null

    init {
        load()
    }

    fun load() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.detail == null, errorMessage = null) }
            observeMeetingDetail(meetingId)
                .catch { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
                .collect { detail ->
                    if (detail == null) {
                        if (_uiState.value.isDeleting || _uiState.value.isDeleted) return@collect
                        domainSuggestedEvents = emptyList()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                detail = null,
                                errorMessage = "Không tìm thấy cuộc họp hoặc cuộc họp đã bị xóa"
                            )
                        }
                    } else {
                        domainSuggestedEvents = detail.suggestedEvents
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                detail = detail.toUi(),
                                errorMessage = null
                            )
                        }
                    }
                }
        }
    }

    /** Cập nhật giao diện ngay (optimistic), rồi lưu lên Firestore; lỗi thì hoàn tác. */
    fun onToggleActionItem(actionItemId: String) {
        val current = _uiState.value.detail ?: return
        val item = current.actionItems.firstOrNull { it.id == actionItemId } ?: return
        val newDone = !item.done
        setLocalDone(actionItemId, newDone)

        viewModelScope.launch {
            setActionItemDone(actionItemId, newDone).onFailure { error ->
                setLocalDone(actionItemId, !newDone)
                _uiState.update { it.copy(transientMessage = error.toUserMessage()) }
            }
        }
    }

    fun onAddAllSuggestedEventsToCalendar() {
        val events = domainSuggestedEvents
        if (events.isEmpty() || _uiState.value.isSyncingCalendar) return
        _uiState.update { it.copy(isSyncingCalendar = true) }
        val fallbackDescription = _uiState.value.detail?.meeting?.summary.orEmpty()
        viewModelScope.launch {
            addEventsToDeviceCalendar(events, fallbackDescription = fallbackDescription)
                .onSuccess { result ->
                    val message = when {
                        result.addedCount > 0 && result.skippedCount > 0 ->
                            "Đã thêm ${result.addedCount} sự kiện vào lịch (bỏ qua ${result.skippedCount} sự kiện đã có)"
                        result.addedCount > 0 ->
                            "Đã thêm tất cả ${result.addedCount} sự kiện vào lịch của máy"
                        else ->
                            "Tất cả sự kiện đều đã có trong lịch của máy"
                    }
                    _uiState.update { it.copy(isSyncingCalendar = false, transientMessage = message) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingCalendar = false,
                            transientMessage = error.message ?: "Không thể thêm sự kiện vào lịch thiết bị"
                        )
                    }
                }
        }
    }

    fun onCalendarPermissionDenied() {
        _uiState.update {
            it.copy(transientMessage = "Cần cấp quyền Lịch để tự động thêm sự kiện vào thiết bị")
        }
    }

    fun onDeleteMeeting() {
        if (_uiState.value.isDeleting || _uiState.value.isDeleted) return
        _uiState.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            deleteMeetingUseCase(meetingId)
                .onSuccess {
                    observeJob?.cancel()
                    _uiState.update { it.copy(isDeleting = false, isDeleted = true) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onTransientMessageShown() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    private fun setLocalDone(actionItemId: String, done: Boolean) {
        _uiState.update { state ->
            val detail = state.detail ?: return@update state
            state.copy(
                detail = detail.copy(
                    actionItems = detail.actionItems.map { if (it.id == actionItemId) it.copy(done = done) else it }
                )
            )
        }
    }
}
