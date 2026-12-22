package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.flow.Flow

class ObserveFoldersUseCase(private val meetingRepository: MeetingRepository) {
    operator fun invoke(): Flow<List<Folder>> = meetingRepository.observeFolders()
}
