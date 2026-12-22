package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.flow.Flow

class ObserveMeetingsUseCase(private val meetingRepository: MeetingRepository) {
    operator fun invoke(): Flow<List<Meeting>> = meetingRepository.observeMeetings()
}
