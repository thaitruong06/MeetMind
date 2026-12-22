package com.team7.meetmind.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.usecase.calendar.AddEventsToDeviceCalendarUseCase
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
    private val addEventsToDeviceCalendar: AddEventsToDeviceCalendarUseCase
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
