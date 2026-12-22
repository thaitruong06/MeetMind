package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.repository.MeetingRepository
import com.team7.meetmind.domain.repository.SavedRecordingRepository

/**
 * Xóa toàn bộ cuộc họp: dừng phát nếu đang nghe, xóa sạch dữ liệu liên quan trên Firestore
 * (meetings, transcriptLines, actionItems, calendarEvents) và xóa file audio `.m4a` cục bộ nếu có.
 */
class DeleteMeetingUseCase(
    private val meetingRepository: MeetingRepository,
    private val savedRecordingRepository: SavedRecordingRepository
) {
    suspend operator fun invoke(meetingId: String): Result<Unit> {
        if (savedRecordingRepository.playingMeetingId.value == meetingId) {
            savedRecordingRepository.stopPlayback()
        }
        return meetingRepository.deleteMeeting(meetingId).onSuccess {
            savedRecordingRepository.deleteLocalAudio(meetingId)
        }
    }
}
