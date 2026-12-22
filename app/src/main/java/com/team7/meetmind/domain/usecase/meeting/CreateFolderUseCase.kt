package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.repository.MeetingRepository

class CreateFolderUseCase(private val meetingRepository: MeetingRepository) {
    suspend operator fun invoke(name: String, colorHex: String): Result<Folder> =
        meetingRepository.createFolder(name, colorHex)
}
