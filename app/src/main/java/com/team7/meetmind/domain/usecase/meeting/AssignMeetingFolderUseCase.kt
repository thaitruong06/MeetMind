package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.repository.MeetingRepository

class AssignMeetingFolderUseCase(private val meetingRepository: MeetingRepository) {
    suspend operator fun invoke(meetingId: String, folderId: String?): Result<Unit> =
        meetingRepository.assignMeetingFolder(meetingId, folderId)
}
