package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.repository.MeetingRepository
import java.time.LocalDate

class AddActionItemUseCase(
    private val meetingRepository: MeetingRepository
) {
    suspend operator fun invoke(
        meetingId: String,
        content: String,
        assignee: String,
        dueDate: LocalDate?
    ): Result<ActionItem> = meetingRepository.addActionItem(meetingId, content, assignee, dueDate)
}
