package com.team7.meetmind

import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingRepository
import com.team7.meetmind.domain.usecase.meeting.SearchMeetingsUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SearchMeetingsUseCaseTest {

    private val sampleMeetings = listOf(
        Meeting(
            id = "m1",
            title = "Họp Sprint 12",
            summary = "Bàn về phạm vi phát hành bản beta",
            startedAt = Instant.parse("2026-12-20T08:00:00Z"),
            durationSeconds = 1800,
            folderId = "f-prod",
            folderName = "Sản phẩm",
            folderColorHex = "#5B5FEF",
            tags = listOf("sprint", "beta"),
            participants = listOf("AN", "BM"),
            pendingActionItems = 2
        ),
        Meeting(
            id = "m2",
            title = "Ôn tập Đồ án Android",
            summary = "Tối ưu nhận diện Sherpa-ONNX offline",
            startedAt = Instant.parse("2026-12-21T09:00:00Z"),
            durationSeconds = 2400,
            folderId = "f-study",
            folderName = "Học tập",
            folderColorHex = "#2E9E6B",
            tags = listOf("android", "ai"),
            participants = listOf("TR", "LN"),
            pendingActionItems = 0
        ),
        Meeting(
            id = "m3",
            title = "Đồng bộ Marketing Quý 1",
            summary = "Lên kế hoạch truyền thông cho sản phẩm mới",
            startedAt = Instant.parse("2026-12-22T10:00:00Z"),
            durationSeconds = 1200,
            folderId = "f-prod",
            folderName = "Sản phẩm",
            folderColorHex = "#5B5FEF",
            tags = listOf("marketing", "q1"),
            participants = listOf("TR", "KH"),
            pendingActionItems = 1
        )
    )

    @Test
    fun blankQueryReturnsAllMeetings() = runBlocking {
        val useCase = SearchMeetingsUseCase(FakeSearchMeetingRepository(Result.success(sampleMeetings)))
        val result = useCase(query = "   ")
        assertTrue(result.isSuccess)
        assertEquals(listOf("m1", "m2", "m3"), result.getOrThrow().map { it.id })
    }

    @Test
    fun matchesCaseInsensitivelyAcrossAllSearchableFields() = runBlocking {
        val useCase = SearchMeetingsUseCase(FakeSearchMeetingRepository(Result.success(sampleMeetings)))

        // title
        assertEquals(listOf("m1"), useCase("sprint 12").getOrThrow().map { it.id })
        // summary
        assertEquals(listOf("m2"), useCase("SHERPA-ONNX").getOrThrow().map { it.id })
        // tags
        assertEquals(listOf("m3"), useCase("MARKETING").getOrThrow().map { it.id })
        // participants
        assertEquals(listOf("m2", "m3"), useCase("tr").getOrThrow().map { it.id })
        // folderName
        assertEquals(listOf("m1", "m3"), useCase("sản phẩm").getOrThrow().map { it.id })
    }

    @Test
    fun filtersByFolderIdAndOnlyPendingActions() = runBlocking {
        val useCase = SearchMeetingsUseCase(FakeSearchMeetingRepository(Result.success(sampleMeetings)))

        val prodOnly = useCase(query = "", folderId = "f-prod").getOrThrow()
        assertEquals(listOf("m1", "m3"), prodOnly.map { it.id })

        val pendingOnly = useCase(query = "", onlyPendingActions = true).getOrThrow()
        assertEquals(listOf("m1", "m3"), pendingOnly.map { it.id })

        val combined = useCase(query = "tr", folderId = "f-prod", onlyPendingActions = true).getOrThrow()
        assertEquals(listOf("m3"), combined.map { it.id })

        val noMatch = useCase(query = "beta", folderId = "f-study", onlyPendingActions = true).getOrThrow()
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun propagatesRepositoryFailure() = runBlocking {
        val failure = IllegalStateException("Mất kết nối mạng")
        val useCase = SearchMeetingsUseCase(FakeSearchMeetingRepository(Result.failure(failure)))

        val result = useCase("sprint")
        assertTrue(result.isFailure)
        assertEquals("Mất kết nối mạng", result.exceptionOrNull()?.message)
    }

    private class FakeSearchMeetingRepository(
        private val meetingsResult: Result<List<Meeting>>
    ) : MeetingRepository {
        override fun observeMeetings(): Flow<List<Meeting>> = flowOf(emptyList())
        override fun observeMeetingDetail(meetingId: String): Flow<MeetingDetail?> = flowOf(null)
        override fun observeFolders(): Flow<List<Folder>> = flowOf(emptyList())
        override fun observeUpcomingEvents(): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override suspend fun getMeetings(): Result<List<Meeting>> = meetingsResult
        override suspend fun getMeetingDetail(meetingId: String): Result<MeetingDetail> = error("Not used")
        override suspend fun getFolders(): Result<List<Folder>> = Result.success(emptyList())
        override suspend fun getUpcomingEvents(): Result<List<CalendarEvent>> = Result.success(emptyList())
        override suspend fun setActionItemDone(actionItemId: String, done: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun setCalendarEventAutoRecord(eventId: String, autoRecord: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun updateMeetingInfo(meetingId: String, title: String, summary: String): Result<Unit> = Result.success(Unit)
        override suspend fun addActionItem(meetingId: String, content: String, assignee: String, dueDate: LocalDate?): Result<ActionItem> = error("Not used")
        override suspend fun deleteActionItem(actionItemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun saveAiAnalysis(meetingId: String, startedAt: Instant, durationSeconds: Int, analysis: MeetingAiAnalysis): Result<Unit> = Result.success(Unit)
        override suspend fun deleteMeeting(meetingId: String): Result<Unit> = Result.success(Unit)
        override suspend fun createFolder(name: String, colorHex: String): Result<Folder> = error("Not used")
        override suspend fun deleteFolder(folderId: String): Result<Unit> = Result.success(Unit)
        override suspend fun assignMeetingFolder(meetingId: String, folderId: String?): Result<Unit> = Result.success(Unit)
    }
}
