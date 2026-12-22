package com.team7.meetmind.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.data.mapper.mapDataFailure
import com.team7.meetmind.data.mapper.toDomain
import com.team7.meetmind.data.remote.dto.toActionItemDto
import com.team7.meetmind.data.remote.dto.toCalendarEventDto
import com.team7.meetmind.data.remote.dto.toFolderDto
import com.team7.meetmind.data.remote.dto.toMeetingDto
import com.team7.meetmind.data.remote.dto.toTranscriptLineDto
import com.team7.meetmind.domain.error.AuthException
import com.team7.meetmind.domain.error.DataException
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.util.Date

/**
 * Đọc/ghi dữ liệu cuộc họp qua Cloud Firestore. Mọi dữ liệu nằm dưới users/{uid}/... và
 * Firestore Security Rules (firebase/firestore.rules) chỉ cho đúng chủ tài khoản truy cập.
 *
 * Cấu trúc:
 *   users/{uid}/folders/{folderId}
 *   users/{uid}/meetings/{meetingId}
 *   users/{uid}/meetings/{meetingId}/transcriptLines/{lineId}
 *   users/{uid}/actionItems/{itemId}          (có field meetingId)
 *   users/{uid}/calendarEvents/{eventId}
 *
 * Firestore không có JOIN nên số việc chưa xong / số cuộc họp trong thư mục được đếm ở đây,
 * không lưu dư thừa trong document (tránh lệch số liệu).
 */
class MeetingRepositoryImpl(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) : MeetingRepository {

    private fun userDoc(): DocumentReference {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        return firestore.collection(USERS).document(uid)
    }

    override suspend fun getMeetings(): Result<List<Meeting>> = suspendRunCatching {
        val user = userDoc()
        coroutineScope {
            val folders = async { user.collection(FOLDERS).get().await() }
            val meetings = async {
                user.collection(MEETINGS).orderBy("startedAt", Query.Direction.DESCENDING).get().await()
            }
            val items = async { user.collection(ACTION_ITEMS).get().await() }

            val folderById = folders.await().documents.map { it.toFolderDto() }.associateBy { it.id }
            val pendingByMeeting = items.await().documents
                .map { it.toActionItemDto() }
                .filter { !it.done }
                .groupingBy { it.meetingId }
                .eachCount()

            meetings.await().documents.map { doc ->
                val dto = doc.toMeetingDto()
                dto.toDomain(
                    folder = dto.folderId?.let { folderById[it] },
                    pendingActionItems = pendingByMeeting[dto.id] ?: 0
                )
            }
        }
    }.mapDataFailure()

    override suspend fun getMeetingDetail(meetingId: String): Result<MeetingDetail> = suspendRunCatching {
        val user = userDoc()
        val meetingRef = user.collection(MEETINGS).document(meetingId)
        coroutineScope {
            val meetingSnap = async { meetingRef.get().await() }
            val transcript = async {
                meetingRef.collection(TRANSCRIPT_LINES).orderBy("startSeconds").get().await()
            }
            val items = async {
                user.collection(ACTION_ITEMS).whereEqualTo("meetingId", meetingId).get().await()
            }
            val events = async {
                user.collection(CALENDAR_EVENTS).whereEqualTo("meetingId", meetingId).get().await()
            }

            val snap = meetingSnap.await()
            if (!snap.exists()) throw DataException.NotFound()
            val meetingDto = snap.toMeetingDto()

            val folder = meetingDto.folderId?.let { folderId ->
                user.collection(FOLDERS).document(folderId).get().await()
                    .takeIf { it.exists() }?.toFolderDto()
            }

            val actionItems = items.await().documents
                .map { it.toActionItemDto() }
                .sortedBy { it.createdAt?.seconds ?: 0L }

            val suggestedEvents = events.await().documents
                .map { it.toCalendarEventDto().toDomain() }
                .sortedBy { it.startsAt }

            MeetingDetail(
                meeting = meetingDto.toDomain(folder, pendingActionItems = actionItems.count { !it.done }),
                transcript = transcript.await().documents.map { it.toTranscriptLineDto().toDomain() },
                actionItems = actionItems.map { it.toDomain() },
                suggestedEvents = suggestedEvents
            )
        }
    }.mapDataFailure()

    override suspend fun getFolders(): Result<List<Folder>> = suspendRunCatching {
        val user = userDoc()
        coroutineScope {
            val folders = async { user.collection(FOLDERS).orderBy("createdAt").get().await() }
            val meetings = async { user.collection(MEETINGS).get().await() }

            val countByFolder = meetings.await().documents
                .mapNotNull { it.getString("folderId") }
                .groupingBy { it }
                .eachCount()

            folders.await().documents.map { doc ->
                val dto = doc.toFolderDto()
                dto.toDomain(meetingCount = countByFolder[dto.id] ?: 0)
            }
        }
    }.mapDataFailure()

    override suspend fun getUpcomingEvents(): Result<List<CalendarEvent>> = suspendRunCatching {
        // Lọc theo endsAt thì Firestore bắt buộc orderBy endsAt; sắp xếp lại theo giờ bắt đầu ở đây.
        userDoc().collection(CALENDAR_EVENTS)
            .whereGreaterThanOrEqualTo("endsAt", Timestamp.now())
            .orderBy("endsAt")
            .get().await()
            .documents
            .map { it.toCalendarEventDto().toDomain() }
            .sortedBy { it.startsAt }
    }.mapDataFailure()

    override suspend fun setActionItemDone(actionItemId: String, done: Boolean): Result<Unit> =
        suspendRunCatching {
            // Khi offline, lời gọi này chỉ hoàn tất sau khi máy chủ xác nhận; ghi chờ vẫn nằm trong
            // hàng đợi của Firestore và tự đồng bộ khi có mạng.
            userDoc().collection(ACTION_ITEMS).document(actionItemId).update("done", done).await()
            Unit
        }.mapDataFailure()

    override suspend fun saveAiAnalysis(
        meetingId: String,
        startedAt: Instant,
        durationSeconds: Int,
        analysis: MeetingAiAnalysis
    ): Result<Unit> = suspendRunCatching {
        val user = userDoc()
        val meetingRef = user.collection(MEETINGS).document(meetingId)
        val transcriptCol = meetingRef.collection(TRANSCRIPT_LINES)
        val actionItemsCol = user.collection(ACTION_ITEMS)
        val eventsCol = user.collection(CALENDAR_EVENTS)

        val (oldLines, oldItems, oldEvents) = coroutineScope {
            val linesTask = async { transcriptCol.get().await() }
            val itemsTask = async { actionItemsCol.whereEqualTo("meetingId", meetingId).get().await() }
            val eventsTask = async { eventsCol.whereEqualTo("meetingId", meetingId).get().await() }
            Triple(linesTask.await(), itemsTask.await(), eventsTask.await())
        }

        val operations = mutableListOf<WriteBatch.() -> Unit>()

        // Xóa dữ liệu AI cũ của cùng meetingId để phân tích lại không bị trùng.
        oldLines.documents.forEach { doc -> operations += { delete(doc.reference) } }
        oldItems.documents.forEach { doc -> operations += { delete(doc.reference) } }
        oldEvents.documents.forEach { doc -> operations += { delete(doc.reference) } }

        val meetingPayload = mapOf(
            "title" to analysis.title,
            "recordingTitle" to analysis.title,
            "summary" to analysis.summary,
            "startedAt" to Timestamp(Date.from(startedAt)),
            "durationSeconds" to durationSeconds,
            "tags" to analysis.tags,
            "participants" to analysis.participants,
            "analyzedAt" to Timestamp.now()
        )
        // Dùng merge() để giữ nguyên status="SAVED" và audioFileName của bản ghi trên thiết bị.
        operations += { set(meetingRef, meetingPayload, SetOptions.merge()) }

        analysis.transcriptLines.forEach { line ->
            val ref = transcriptCol.document()
            val data = mapOf(
                "speaker" to line.speaker,
                "startSeconds" to line.startSeconds,
                "text" to line.text
            )
            operations += { set(ref, data) }
        }

        val baseSeconds = Instant.now().epochSecond
        analysis.actionItems.forEachIndexed { index, item ->
            val ref = actionItemsCol.document()
            val data = mapOf(
                "meetingId" to meetingId,
                "content" to item.content,
                "assignee" to item.assignee,
                "dueDate" to item.dueDate?.toString(),
                "done" to false,
                "createdAt" to Timestamp(baseSeconds + index, 0)
            )
            operations += { set(ref, data) }
        }

        analysis.suggestedEvents.forEach { event ->
            val ref = eventsCol.document()
            val data = mapOf(
                "meetingId" to meetingId,
                "title" to event.title,
                "description" to event.description,
                "startsAt" to Timestamp(Date.from(event.startsAt)),
                "endsAt" to Timestamp(Date.from(event.endsAt)),
                "autoRecord" to false
            )
            operations += { set(ref, data) }
        }

        // Firestore giới hạn tối đa 500 thao tác mỗi WriteBatch.
        operations.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { op -> batch.op() }
            batch.commit().await()
        }
        Unit
    }.mapDataFailure()

    private companion object {
        const val USERS = "users"
        const val FOLDERS = "folders"
        const val MEETINGS = "meetings"
        const val TRANSCRIPT_LINES = "transcriptLines"
        const val ACTION_ITEMS = "actionItems"
        const val CALENDAR_EVENTS = "calendarEvents"
        const val BATCH_CHUNK_SIZE = 450
    }
}
