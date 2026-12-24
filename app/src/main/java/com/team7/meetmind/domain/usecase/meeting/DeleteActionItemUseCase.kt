package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.repository.MeetingRepository

class DeleteActionItemUseCase(
    private val meetingRepository: MeetingRepository
) {
    suspend operator fun invoke(actionItemId: String): Result<Unit> =
        meetingRepository.deleteActionItem(actionItemId)
}
