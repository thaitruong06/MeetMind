package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.CalendarEvent

interface MeetingReminderScheduler {
    fun scheduleReminder(event: CalendarEvent, allowImmediateForOngoing: Boolean = false)
    fun cancelReminder(eventId: String)

    companion object {
        const val EXTRA_OPEN_RECORDING = "com.team7.meetmind.extra.OPEN_RECORDING"
    }
}
