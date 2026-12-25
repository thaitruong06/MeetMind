package com.team7.meetmind.domain.usecase.calendar

import com.team7.meetmind.domain.repository.MeetingRepository

class SetEventAutoRecordUseCase(
    private val meetingRepository: MeetingRepository
) {
    suspend operator fun invoke(eventId: String, autoRecord: Boolean): Result<Unit> =
        meetingRepository.setCalendarEventAutoRecord(eventId, autoRecord)
}
