package com.team7.meetmind.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.repository.MeetingReminderScheduler
import com.team7.meetmind.domain.usecase.calendar.AddEventsToDeviceCalendarUseCase
import com.team7.meetmind.domain.usecase.calendar.SetEventAutoRecordUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveUpcomingEventsUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import com.team7.meetmind.presentation.model.CalendarEventUi
import com.team7.meetmind.presentation.model.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CalendarUiState(
    val isLoading: Boolean = true,
    val isSyncingCalendar: Boolean = false,
    val events: List<CalendarEventUi> = emptyList(),
    val errorMessage: String? = null,
    val syncMessage: String? = null
)

class CalendarViewModel(
    private val observeUpcomingEvents: ObserveUpcomingEventsUseCase,
    private val addEventsToDeviceCalendar: AddEventsToDeviceCalendarUseCase,
    private val setEventAutoRecord: SetEventAutoRecordUseCase,
    private val reminderScheduler: MeetingReminderScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    private var domainEvents: List<CalendarEvent> = emptyList()
    private var observeJob: Job? = null

    init {
        startObserving()
    }

    fun refresh() = startObserving()

    private fun startObserving() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.events.isEmpty(), errorMessage = null) }
            observeUpcomingEvents()
                .catch { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
                .collect { events ->
                    domainEvents = events
                    events.filter { it.autoRecord }.forEach { event ->
                        reminderScheduler.scheduleReminder(event, allowImmediateForOngoing = false)
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            events = events.map { e -> e.toUi() },
                            errorMessage = null
                        )
                    }
                }
        }
    }

    fun onToggleAutoRecord(eventId: String) {
        val target = domainEvents.firstOrNull { it.id == eventId } ?: return
        val nextValue = !target.autoRecord
        updateLocalAutoRecord(eventId, nextValue)
        viewModelScope.launch {
            setEventAutoRecord(eventId, nextValue)
                .onSuccess {
                    if (nextValue) {
                        reminderScheduler.scheduleReminder(
                            target.copy(autoRecord = true),
                            allowImmediateForOngoing = true
                        )
                        _uiState.update {
                            it.copy(syncMessage = "Đã bật nhắc ghi âm cho \"${target.title}\"")
                        }
                    } else {
                        reminderScheduler.cancelReminder(eventId)
                        _uiState.update {
                            it.copy(syncMessage = "Đã tắt nhắc ghi âm cho \"${target.title}\"")
                        }
                    }
                }
                .onFailure { error ->
                    updateLocalAutoRecord(eventId, !nextValue)
                    _uiState.update { it.copy(syncMessage = error.toUserMessage()) }
                }
        }
    }

    fun onNotificationPermissionDenied() {
        _uiState.update {
            it.copy(syncMessage = "Cần cấp quyền Thông báo để nhận lời nhắc ghi âm khi đến giờ họp")
        }
    }

    private fun updateLocalAutoRecord(eventId: String, autoRecord: Boolean) {
        domainEvents = domainEvents.map { if (it.id == eventId) it.copy(autoRecord = autoRecord) else it }
        _uiState.update { state ->
            state.copy(events = state.events.map { if (it.id == eventId) it.copy(autoRecord = autoRecord) else it })
        }
    }

    fun onAddAllToDeviceCalendar() {
        val events = domainEvents
        if (events.isEmpty() || _uiState.value.isSyncingCalendar) return
        _uiState.update { it.copy(isSyncingCalendar = true) }
        viewModelScope.launch {
            addEventsToDeviceCalendar(events)
                .onSuccess { result ->
                    val message = when {
                        result.addedCount > 0 && result.skippedCount > 0 ->
                            "Đã thêm ${result.addedCount} sự kiện vào lịch máy (bỏ qua ${result.skippedCount} sự kiện đã có)"
                        result.addedCount > 0 ->
                            "Đã thêm tất cả ${result.addedCount} sự kiện vào lịch máy"
                        else ->
                            "Tất cả sự kiện đều đã có trong lịch máy"
                    }
                    _uiState.update { it.copy(isSyncingCalendar = false, syncMessage = message) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingCalendar = false,
                            syncMessage = error.message ?: "Không thể thêm sự kiện vào lịch máy"
                        )
                    }
                }
        }
    }

    fun onCalendarPermissionDenied() {
        _uiState.update {
            it.copy(syncMessage = "Cần cấp quyền Lịch để thêm sự kiện vào thiết bị")
        }
    }

    fun onSyncMessageShown() {
        _uiState.update { it.copy(syncMessage = null) }
    }
}
