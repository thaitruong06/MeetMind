package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.repository.MeetingRepository

class UpdateMeetingInfoUseCase(
    private val meetingRepository: MeetingRepository
) {
    suspend operator fun invoke(
        meetingId: String,
        title: String,
        summary: String
    ): Result<Unit> = meetingRepository.updateMeetingInfo(meetingId, title, summary)
}
