package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.flow.Flow

class ObserveMeetingDetailUseCase(private val meetingRepository: MeetingRepository) {
    operator fun invoke(meetingId: String): Flow<MeetingDetail?> =
        meetingRepository.observeMeetingDetail(meetingId)
}
