package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.flow.Flow

class ObserveUpcomingEventsUseCase(private val meetingRepository: MeetingRepository) {
    operator fun invoke(): Flow<List<CalendarEvent>> = meetingRepository.observeUpcomingEvents()
}
