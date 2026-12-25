package com.team7.meetmind.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.repository.CalendarConnectionStatus
import com.team7.meetmind.domain.repository.CalendarSyncResult
import com.team7.meetmind.domain.repository.DeviceCalendarRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone

/**
 * Ghi trực tiếp danh sách sự kiện vào lịch của thiết bị qua `ContentResolver`
 * (`CalendarContract.Events`). Ưu tiên lịch Google chính đang hiển thị để hệ thống tự đồng bộ
 * lên Google Calendar; đồng thời kiểm tra chống ghi trùng khi người dùng bấm lại.
 */
class DeviceCalendarRepositoryImpl(
    context: Context
) : DeviceCalendarRepository {
    private val appContext = context.applicationContext

    override suspend fun getConnectionStatus(): CalendarConnectionStatus =
        withContext(Dispatchers.IO) {
            if (!hasCalendarPermissions()) {
                return@withContext CalendarConnectionStatus(hasPermission = false)
            }

            var bestScore = -1
            var bestAccountName: String? = null
            var bestDisplayName: String? = null
            var bestIsGoogle = false

            runCatching {
                val projection = arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Calendars.IS_PRIMARY,
                    CalendarContract.Calendars.VISIBLE
                )
                appContext.contentResolver.query(
                    CalendarContract.Calendars.CONTENT_URI,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val accountNameCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                    val accountTypeCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                    val displayNameCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                    val accessCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                    val primaryCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                    val visibleCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)

                    while (cursor.moveToNext()) {
                        val accessLevel = cursor.getInt(accessCol)
                        if (accessLevel < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue

                        val isPrimary = cursor.getInt(primaryCol) == 1
                        val isVisible = cursor.getInt(visibleCol) == 1
                        val isGoogle = cursor.getString(accountTypeCol) == GOOGLE_ACCOUNT_TYPE

                        val score = when {
                            isPrimary && isVisible && isGoogle -> 5
                            isPrimary && isVisible -> 4
                            isVisible && isGoogle -> 3
                            isVisible -> 2
                            else -> 1
                        }
                        if (score > bestScore) {
                            bestScore = score
                            bestAccountName = cursor.getString(accountNameCol)?.takeIf { it.isNotBlank() }
                            bestDisplayName = cursor.getString(displayNameCol)?.takeIf { it.isNotBlank() }
                            bestIsGoogle = isGoogle
                        }
                    }
                }
            }

            CalendarConnectionStatus(
                hasPermission = true,
                accountName = bestAccountName,
                calendarDisplayName = bestDisplayName,
                isGoogleAccount = bestIsGoogle
            )
        }

    override suspend fun insertEvents(
        events: List<CalendarEvent>,
        fallbackDescription: String
    ): Result<CalendarSyncResult> = suspendRunCatching {
        withContext(Dispatchers.IO) {
            if (events.isEmpty()) {
                return@withContext CalendarSyncResult(addedCount = 0, skippedCount = 0)
            }

            if (!hasCalendarPermissions()) {
                throw SecurityException("Cần cấp quyền đọc và ghi Lịch để thêm sự kiện")
            }

            val resolver = appContext.contentResolver
            val calendarId = findPrimaryWritableCalendarId()
                ?: error("Không tìm thấy lịch nào có thể ghi trên thiết bị. Hãy kiểm tra tài khoản Google Calendar.")

            val timeZoneId = TimeZone.getDefault().id
            var addedCount = 0
            var skippedCount = 0

            events.forEach { event ->
                val title = event.title.trim().ifBlank { return@forEach }
                val startMillis = event.startsAt.toEpochMilli()
                val rawEndMillis = event.endsAt.toEpochMilli()
                val endMillis = if (rawEndMillis > startMillis) {
                    rawEndMillis
                } else {
                    startMillis + DEFAULT_DURATION_MILLIS
                }

                if (eventExists(calendarId, title, startMillis, endMillis)) {
                    skippedCount++
                    return@forEach
                }

                val description = event.description.trim().ifBlank { fallbackDescription.trim() }
                val values = ContentValues().apply {
                    put(CalendarContract.Events.CALENDAR_ID, calendarId)
                    put(CalendarContract.Events.TITLE, title)
                    put(CalendarContract.Events.DESCRIPTION, description)
                    put(CalendarContract.Events.DTSTART, startMillis)
                    put(CalendarContract.Events.DTEND, endMillis)
                    put(CalendarContract.Events.EVENT_TIMEZONE, timeZoneId)
                    put(CalendarContract.Events.HAS_ALARM, 1)
                }

                val insertedUri = resolver.insert(CalendarContract.Events.CONTENT_URI, values)
                if (insertedUri != null) {
                    addedCount++
                    runCatching {
                        val eventId = ContentUris.parseId(insertedUri)
                        val reminder = ContentValues().apply {
                            put(CalendarContract.Reminders.EVENT_ID, eventId)
                            put(CalendarContract.Reminders.MINUTES, DEFAULT_REMINDER_MINUTES)
                            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                        }
                        resolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder)
                    }
                }
            }

            CalendarSyncResult(addedCount = addedCount, skippedCount = skippedCount)
        }
    }

    private fun hasCalendarPermissions(): Boolean {
        val canRead = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        val canWrite = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        return canRead && canWrite
    }

    private fun findPrimaryWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE
        )

        var bestId: Long? = null
        var bestScore = -1

        appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val accountTypeCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
            val accessCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
            val primaryCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
            val visibleCol = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)

            while (cursor.moveToNext()) {
                val accessLevel = cursor.getInt(accessCol)
                if (accessLevel < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue

                val isPrimary = cursor.getInt(primaryCol) == 1
                val isVisible = cursor.getInt(visibleCol) == 1
                val isGoogle = cursor.getString(accountTypeCol) == GOOGLE_ACCOUNT_TYPE

                val score = when {
                    isPrimary && isVisible && isGoogle -> 5
                    isPrimary && isVisible -> 4
                    isVisible && isGoogle -> 3
                    isVisible -> 2
                    else -> 1
                }
                if (score > bestScore) {
                    bestScore = score
                    bestId = cursor.getLong(idCol)
                }
            }
        }

        return bestId
    }

    private fun eventExists(
        calendarId: Long,
        title: String,
        startMillis: Long,
        endMillis: Long
    ): Boolean {
        val selection =
            "${CalendarContract.Events.CALENDAR_ID} = ? AND " +
                "${CalendarContract.Events.TITLE} = ? AND " +
                "${CalendarContract.Events.DTSTART} = ? AND " +
                "${CalendarContract.Events.DTEND} = ? AND " +
                "${CalendarContract.Events.DELETED} != 1"
        val args = arrayOf(
            calendarId.toString(),
            title,
            startMillis.toString(),
            endMillis.toString()
        )
        return appContext.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events._ID),
            selection,
            args,
            null
        )?.use { cursor -> cursor.moveToFirst() } ?: false
    }

    private companion object {
        const val GOOGLE_ACCOUNT_TYPE = "com.google"
        const val DEFAULT_DURATION_MILLIS = 3_600_000L
        const val DEFAULT_REMINDER_MINUTES = 15
    }
}
