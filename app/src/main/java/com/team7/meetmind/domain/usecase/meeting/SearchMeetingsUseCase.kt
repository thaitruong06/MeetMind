package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.repository.MeetingRepository

/**
 * Tìm theo tiêu đề, tóm tắt, thẻ tag, người tham gia và tên thư mục; đồng thời hỗ trợ lọc theo
 * thư mục và trạng thái còn việc cần làm. Hiện lọc trên danh sách đã tải về (đủ dùng cho đồ án);
 * khi dữ liệu lớn có thể chuyển sang full-text search mà không phải sửa tầng presentation.
 */
class SearchMeetingsUseCase(private val meetingRepository: MeetingRepository) {
    suspend operator fun invoke(
        query: String,
        folderId: String? = null,
        onlyPendingActions: Boolean = false
    ): Result<List<Meeting>> =
        meetingRepository.getMeetings().map { meetings ->
            filterMeetings(
                meetings = meetings,
                query = query,
                folderId = folderId,
                onlyPendingActions = onlyPendingActions
            )
        }

    fun filterMeetings(
        meetings: List<Meeting>,
        query: String,
        folderId: String? = null,
        onlyPendingActions: Boolean = false
    ): List<Meeting> {
        val q = query.trim()
        val cleanFolderId = folderId?.trim()?.takeIf { it.isNotEmpty() }
        return meetings.filter { meeting ->
            val matchesFolder = cleanFolderId == null || meeting.folderId == cleanFolderId
            val matchesPending = !onlyPendingActions || meeting.pendingActionItems > 0
            val matchesQuery = q.isEmpty() ||
                meeting.title.contains(q, ignoreCase = true) ||
                meeting.summary.contains(q, ignoreCase = true) ||
                meeting.tags.any { tag -> tag.contains(q, ignoreCase = true) } ||
                meeting.participants.any { p -> p.contains(q, ignoreCase = true) } ||
                (meeting.folderName?.contains(q, ignoreCase = true) == true)
            matchesFolder && matchesPending && matchesQuery
        }
    }
}
