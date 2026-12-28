package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.GeneratedFlashcard
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.model.RawTranscriptSegment
import java.time.Instant

/**
 * Gửi danh sách đoạn thoại thô cho AI chuẩn hóa câu chữ, tóm tắt ý chính,
 * rút ra việc cần làm và đề xuất lịch hẹn/sự kiện cần đưa vào lịch.
 */
interface MeetingAiAnalyzer {
    suspend fun analyze(
        segments: List<RawTranscriptSegment>,
        meetingStartedAt: Instant,
        fallbackTitle: String
    ): Result<MeetingAiAnalysis>

    suspend fun generateFlashcards(detail: MeetingDetail): Result<List<GeneratedFlashcard>>
}
