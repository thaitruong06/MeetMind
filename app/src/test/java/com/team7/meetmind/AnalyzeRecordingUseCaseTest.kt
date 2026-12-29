package com.team7.meetmind

import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.model.AnalyzedTranscriptLine
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.model.GeneratedFlashcard
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.model.RawTranscriptSegment
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer
import com.team7.meetmind.domain.repository.MeetingRepository
import com.team7.meetmind.domain.repository.SpeechTranscriber
import com.team7.meetmind.domain.usecase.meeting.AnalysisStage
import com.team7.meetmind.domain.usecase.meeting.AnalyzeRecordingUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class AnalyzeRecordingUseCaseTest {

    private val recording = SavedRecording(
        meetingId = "rec-101",
        title = "Bản ghi sáng thứ Hai",
        audioFileName = "rec-101.m4a",
        durationSeconds = 320,
        startedAtMillis = 1_767_000_000_000L,
        fileSizeBytes = 256_000L,
        hasLocalAudio = true,
        isAnalyzed = false
    )

    private val segments = listOf(
        RawTranscriptSegment(startSeconds = 0, endSeconds = 12, text = "chao ca nhom bat dau hop"),
        RawTranscriptSegment(startSeconds = 12, endSeconds = 30, text = "thu sau chot demo")
    )

    private val analysis = MeetingAiAnalysis(
        title = "Họp khởi động tuần",
        summary = "Chốt lịch demo vào thứ Sáu.",
        tags = listOf("demo"),
        participants = listOf("AN"),
        transcriptLines = listOf(AnalyzedTranscriptLine("Người nói 1", 0, "Chào cả nhóm, bắt đầu họp.")),
        actionItems = emptyList(),
        suggestedEvents = emptyList()
    )

    @Test
    fun runsAllThreeStagesInOrderAndPersistsAnalysis() = runBlocking {
        val transcriber = FakeSpeechTranscriber(Result.success(segments))
        val analyzer = FakeMeetingAiAnalyzer(Result.success(analysis))
        val repository = FakeAnalysisMeetingRepository(Result.success(Unit))
        val stages = mutableListOf<AnalysisStage>()

        val useCase = AnalyzeRecordingUseCase(transcriber, analyzer, repository)
        val result = useCase(recording) { stages += it }

        assertTrue(result.isSuccess)
        assertEquals(analysis, result.getOrThrow())
        assertEquals(
            listOf(AnalysisStage.TRANSCRIBING, AnalysisStage.ANALYZING, AnalysisStage.SAVING),
            stages
        )
        assertEquals("rec-101", transcriber.lastMeetingId)
        assertEquals(segments, analyzer.lastSegments)
        assertEquals(Instant.ofEpochMilli(recording.startedAtMillis), analyzer.lastStartedAt)
        assertEquals(recording.title, analyzer.lastFallbackTitle)
        assertEquals("rec-101", repository.savedMeetingId)
        assertEquals(Instant.ofEpochMilli(recording.startedAtMillis), repository.savedStartedAt)
        assertEquals(320, repository.savedDurationSeconds)
        assertEquals(analysis, repository.savedAnalysis)
    }

    @Test
    fun shortCircuitsWhenTranscriptionFails() = runBlocking {
        val transcriber = FakeSpeechTranscriber(Result.failure(RuntimeException("Lỗi giải mã audio")))
        val analyzer = FakeMeetingAiAnalyzer(Result.success(analysis))
        val repository = FakeAnalysisMeetingRepository(Result.success(Unit))
        val stages = mutableListOf<AnalysisStage>()

        val useCase = AnalyzeRecordingUseCase(transcriber, analyzer, repository)
        val result = useCase(recording) { stages += it }

        assertTrue(result.isFailure)
        assertEquals("Lỗi giải mã audio", result.exceptionOrNull()?.message)
        assertEquals(listOf(AnalysisStage.TRANSCRIBING), stages)
        assertFalse(analyzer.called)
        assertFalse(repository.saveCalled)
    }

    @Test
    fun shortCircuitsWhenAiAnalysisFails() = runBlocking {
        val transcriber = FakeSpeechTranscriber(Result.success(segments))
        val analyzer = FakeMeetingAiAnalyzer(Result.failure(IllegalStateException("Quota AI hết")))
        val repository = FakeAnalysisMeetingRepository(Result.success(Unit))
        val stages = mutableListOf<AnalysisStage>()

        val useCase = AnalyzeRecordingUseCase(transcriber, analyzer, repository)
        val result = useCase(recording) { stages += it }

        assertTrue(result.isFailure)
        assertEquals("Quota AI hết", result.exceptionOrNull()?.message)
        assertEquals(listOf(AnalysisStage.TRANSCRIBING, AnalysisStage.ANALYZING), stages)
        assertTrue(analyzer.called)
        assertFalse(repository.saveCalled)
    }

    @Test
    fun propagatesRepositorySaveFailureAfterAllStages() = runBlocking {
        val transcriber = FakeSpeechTranscriber(Result.success(segments))
        val analyzer = FakeMeetingAiAnalyzer(Result.success(analysis))
        val repository = FakeAnalysisMeetingRepository(Result.failure(RuntimeException("Firestore lỗi")))
        val stages = mutableListOf<AnalysisStage>()

        val useCase = AnalyzeRecordingUseCase(transcriber, analyzer, repository)
        val result = useCase(recording) { stages += it }

        assertTrue(result.isFailure)
        assertEquals("Firestore lỗi", result.exceptionOrNull()?.message)
        assertEquals(
            listOf(AnalysisStage.TRANSCRIBING, AnalysisStage.ANALYZING, AnalysisStage.SAVING),
            stages
        )
        assertTrue(repository.saveCalled)
    }

    @Test
    fun usesCurrentInstantWhenStartedAtMillisIsZero() = runBlocking {
        val transcriber = FakeSpeechTranscriber(Result.success(segments))
        val analyzer = FakeMeetingAiAnalyzer(Result.success(analysis))
        val repository = FakeAnalysisMeetingRepository(Result.success(Unit))
        val before = Instant.now()

        val useCase = AnalyzeRecordingUseCase(transcriber, analyzer, repository)
        val result = useCase(recording.copy(startedAtMillis = 0L))

        val after = Instant.now()
        assertTrue(result.isSuccess)
        val passedInstant = analyzer.lastStartedAt!!
        assertTrue(!passedInstant.isBefore(before) && !passedInstant.isAfter(after))
        assertEquals(passedInstant, repository.savedStartedAt)
    }

    private class FakeSpeechTranscriber(
        private val result: Result<List<RawTranscriptSegment>>
    ) : SpeechTranscriber {
        var lastMeetingId: String? = null
        override suspend fun transcribeRecording(meetingId: String): Result<List<RawTranscriptSegment>> {
            lastMeetingId = meetingId
            return result
        }
    }

    private class FakeMeetingAiAnalyzer(
        private val result: Result<MeetingAiAnalysis>
    ) : MeetingAiAnalyzer {
        var called = false
        var lastSegments: List<RawTranscriptSegment>? = null
        var lastStartedAt: Instant? = null
        var lastFallbackTitle: String? = null

        override suspend fun analyze(
            segments: List<RawTranscriptSegment>,
            meetingStartedAt: Instant,
            fallbackTitle: String
        ): Result<MeetingAiAnalysis> {
            called = true
            lastSegments = segments
            lastStartedAt = meetingStartedAt
            lastFallbackTitle = fallbackTitle
            return result
        }

        override suspend fun generateFlashcards(detail: MeetingDetail): Result<List<GeneratedFlashcard>> =
            error("Not used")
    }

    private class FakeAnalysisMeetingRepository(
        private val saveResult: Result<Unit>
    ) : MeetingRepository {
        var saveCalled = false
        var savedMeetingId: String? = null
        var savedStartedAt: Instant? = null
        var savedDurationSeconds: Int? = null
        var savedAnalysis: MeetingAiAnalysis? = null

        override suspend fun saveAiAnalysis(
            meetingId: String,
            startedAt: Instant,
            durationSeconds: Int,
            analysis: MeetingAiAnalysis
        ): Result<Unit> {
            saveCalled = true
            savedMeetingId = meetingId
            savedStartedAt = startedAt
            savedDurationSeconds = durationSeconds
            savedAnalysis = analysis
            return saveResult
        }

        override fun observeMeetings(): Flow<List<Meeting>> = flowOf(emptyList())
        override fun observeMeetingDetail(meetingId: String): Flow<MeetingDetail?> = flowOf(null)
        override fun observeFolders(): Flow<List<Folder>> = flowOf(emptyList())
        override fun observeUpcomingEvents(): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override suspend fun getMeetings(): Result<List<Meeting>> = Result.success(emptyList())
        override suspend fun getMeetingDetail(meetingId: String): Result<MeetingDetail> = error("Not used")
        override suspend fun getFolders(): Result<List<Folder>> = Result.success(emptyList())
        override suspend fun getUpcomingEvents(): Result<List<CalendarEvent>> = Result.success(emptyList())
        override suspend fun setActionItemDone(actionItemId: String, done: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun setCalendarEventAutoRecord(eventId: String, autoRecord: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun updateMeetingInfo(meetingId: String, title: String, summary: String): Result<Unit> = Result.success(Unit)
        override suspend fun addActionItem(meetingId: String, content: String, assignee: String, dueDate: LocalDate?): Result<ActionItem> = error("Not used")
        override suspend fun deleteActionItem(actionItemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteMeeting(meetingId: String): Result<Unit> = Result.success(Unit)
        override suspend fun createFolder(name: String, colorHex: String): Result<Folder> = error("Not used")
        override suspend fun deleteFolder(folderId: String): Result<Unit> = Result.success(Unit)
        override suspend fun assignMeetingFolder(meetingId: String, folderId: String?): Result<Unit> = Result.success(Unit)
    }
}
