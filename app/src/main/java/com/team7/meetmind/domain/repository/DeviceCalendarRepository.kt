package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.CalendarEvent

/**
 * Kết quả sau khi ghi hàng loạt sự kiện vào lịch của thiết bị Android.
 */
data class CalendarSyncResult(
    val addedCount: Int,
    val skippedCount: Int
)

/**
 * Trạng thái quyền và tài khoản lịch chính đang khả dụng trên thiết bị Android.
 */
data class CalendarConnectionStatus(
    val hasPermission: Boolean,
    val accountName: String? = null,
    val calendarDisplayName: String? = null,
    val isGoogleAccount: Boolean = false
) {
    val isConnected: Boolean
        get() = hasPermission && !accountName.isNullOrBlank()
}

/**
 * Ghi ngầm danh sách sự kiện vào lịch máy Android (Google Calendar nếu tài khoản có đồng bộ).
 */
interface DeviceCalendarRepository {
    suspend fun getConnectionStatus(): CalendarConnectionStatus
    suspend fun insertEvents(
        events: List<CalendarEvent>,
        fallbackDescription: String = ""
    ): Result<CalendarSyncResult>
}
