package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.repository.MeetingRepository

class DeleteFolderUseCase(private val meetingRepository: MeetingRepository) {
    suspend operator fun invoke(folderId: String): Result<Unit> =
        meetingRepository.deleteFolder(folderId)
}
