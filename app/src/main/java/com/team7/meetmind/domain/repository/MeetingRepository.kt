package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface MeetingRepository {
    fun observeMeetings(): Flow<List<Meeting>>
    fun observeMeetingDetail(meetingId: String): Flow<MeetingDetail?>
    fun observeFolders(): Flow<List<Folder>>
    fun observeUpcomingEvents(): Flow<List<CalendarEvent>>

    suspend fun getMeetings(): Result<List<Meeting>>
    suspend fun getMeetingDetail(meetingId: String): Result<MeetingDetail>
    suspend fun getFolders(): Result<List<Folder>>
    suspend fun getUpcomingEvents(): Result<List<CalendarEvent>>
    suspend fun setActionItemDone(actionItemId: String, done: Boolean): Result<Unit>
    suspend fun saveAiAnalysis(
        meetingId: String,
        startedAt: Instant,
        durationSeconds: Int,
        analysis: MeetingAiAnalysis
    ): Result<Unit>
    suspend fun deleteMeeting(meetingId: String): Result<Unit>
    suspend fun createFolder(name: String, colorHex: String): Result<Folder>
    suspend fun deleteFolder(folderId: String): Result<Unit>
    suspend fun assignMeetingFolder(meetingId: String, folderId: String?): Result<Unit>
}
