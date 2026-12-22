package com.team7.meetmind.domain.usecase.calendar

import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.repository.CalendarSyncResult
import com.team7.meetmind.domain.repository.DeviceCalendarRepository

/**
 * Ghi ngầm hàng loạt sự kiện vào lịch của thiết bị Android (tự đồng bộ lên Google Calendar
 * nếu máy có gắn tài khoản Google).
 */
class AddEventsToDeviceCalendarUseCase(
    private val repository: DeviceCalendarRepository
) {
    suspend operator fun invoke(
        events: List<CalendarEvent>,
        fallbackDescription: String = ""
    ): Result<CalendarSyncResult> = repository.insertEvents(events, fallbackDescription)
}
