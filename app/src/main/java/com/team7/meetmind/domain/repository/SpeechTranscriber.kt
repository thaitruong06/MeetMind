package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.RawTranscriptSegment

/**
 * Chuyển file ghi âm cuộc họp trên thiết bị sang danh sách các đoạn thoại thô kèm mốc thời gian.
 */
interface SpeechTranscriber {
    suspend fun transcribeRecording(meetingId: String): Result<List<RawTranscriptSegment>>
}
