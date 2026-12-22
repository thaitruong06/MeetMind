package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer
import com.team7.meetmind.domain.repository.MeetingRepository
import com.team7.meetmind.domain.repository.SpeechTranscriber
import java.time.Instant

enum class AnalysisStage {
    TRANSCRIBING,
    ANALYZING,
    SAVING
}

/**
 * Điều phối trọn luồng hậu kỳ cho một bản ghi âm trên thiết bị:
 * 1. Sherpa-ONNX (offline) chuyển `.m4a` sang các đoạn thoại thô kèm mốc giây.
 * 2. Gemini AI (`firebase-ai`) chuẩn hóa câu chữ, tóm tắt, rút việc cần làm và đề xuất lịch hẹn.
 * 3. Lưu toàn bộ kết quả vào Firestore để hiển thị ở Trang chủ, Chi tiết cuộc họp và Lịch họp.
 */
class AnalyzeRecordingUseCase(
    private val speechTranscriber: SpeechTranscriber,
    private val aiAnalyzer: MeetingAiAnalyzer,
    private val meetingRepository: MeetingRepository
) {
    suspend operator fun invoke(
        recording: SavedRecording,
        onStage: (AnalysisStage) -> Unit = {}
    ): Result<MeetingAiAnalysis> {
        onStage(AnalysisStage.TRANSCRIBING)
        val segments = speechTranscriber.transcribeRecording(recording.meetingId)
            .getOrElse { return Result.failure(it) }

        val startedAt = if (recording.startedAtMillis > 0L) {
            Instant.ofEpochMilli(recording.startedAtMillis)
        } else {
            Instant.now()
        }

        onStage(AnalysisStage.ANALYZING)
        val analysis = aiAnalyzer.analyze(
            segments = segments,
            meetingStartedAt = startedAt,
            fallbackTitle = recording.title
        ).getOrElse { return Result.failure(it) }

        onStage(AnalysisStage.SAVING)
        meetingRepository.saveAiAnalysis(
            meetingId = recording.meetingId,
            startedAt = startedAt,
            durationSeconds = recording.durationSeconds,
            analysis = analysis
        ).getOrElse { return Result.failure(it) }

        return Result.success(analysis)
    }
}
