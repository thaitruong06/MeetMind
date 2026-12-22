package com.team7.meetmind.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Kết quả phân tích có cấu trúc do Gemini AI trả về từ danh sách đoạn thoại thô của Sherpa-ONNX.
 */
data class AnalyzedTranscriptLine(
    val speaker: String,
    val startSeconds: Int,
    val text: String
)

data class AnalyzedActionItem(
    val content: String,
    val assignee: String,
    val dueDate: LocalDate?
)

data class AnalyzedCalendarEvent(
    val title: String,
    val description: String,
    val startsAt: Instant,
    val endsAt: Instant
)

data class MeetingAiAnalysis(
    val title: String,
    val summary: String,
    val tags: List<String>,
    val participants: List<String>,
    val transcriptLines: List<AnalyzedTranscriptLine>,
    val actionItems: List<AnalyzedActionItem>,
    val suggestedEvents: List<AnalyzedCalendarEvent>
)
