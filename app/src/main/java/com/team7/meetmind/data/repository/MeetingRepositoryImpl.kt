package com.team7.meetmind.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.data.mapper.mapDataFailure
import com.team7.meetmind.data.mapper.toDataException
import com.team7.meetmind.data.mapper.toDomain
import com.team7.meetmind.data.remote.dto.toActionItemDto
import com.team7.meetmind.data.remote.dto.toCalendarEventDto
import com.team7.meetmind.data.remote.dto.toFolderDto
import com.team7.meetmind.data.remote.dto.toMeetingDto
import com.team7.meetmind.data.remote.dto.toTranscriptLineDto
import com.team7.meetmind.domain.error.AuthException
import com.team7.meetmind.domain.error.DataException
import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Folder
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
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
@OptIn(ExperimentalCoroutinesApi::class)
class MeetingRepositoryImpl(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) : MeetingRepository {

    private fun userDoc(): DocumentReference {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        return firestore.collection(USERS).document(uid)
    }

    private fun authUidFlow(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    private fun Query.snapshotsFlow(): Flow<QuerySnapshot> = callbackFlow {
        val registration = addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toDataException())
            else if (snapshot != null) trySend(snapshot)
        }
        awaitClose { registration.remove() }
    }

    private fun DocumentReference.snapshotsFlow(): Flow<DocumentSnapshot> = callbackFlow {
        val registration = addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toDataException())
            else if (snapshot != null) trySend(snapshot)
        }
        awaitClose { registration.remove() }
    }

    override fun observeMeetings(): Flow<List<Meeting>> =
        authUidFlow().flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                val user = firestore.collection(USERS).document(uid)
                combine(
                    user.collection(FOLDERS).snapshotsFlow(),
                    user.collection(MEETINGS).orderBy("startedAt", Query.Direction.DESCENDING).snapshotsFlow(),
                    user.collection(ACTION_ITEMS).snapshotsFlow()
                ) { foldersSnap, meetingsSnap, itemsSnap ->
                    val folderById = foldersSnap.documents.map { it.toFolderDto() }.associateBy { it.id }
                    val pendingByMeeting = itemsSnap.documents
                        .map { it.toActionItemDto() }
                        .filter { !it.done }
                        .groupingBy { it.meetingId }
                        .eachCount()

                    meetingsSnap.documents.map { doc ->
                        val dto = doc.toMeetingDto()
                        dto.toDomain(
                            folder = dto.folderId?.let { folderById[it] },
                            pendingActionItems = pendingByMeeting[dto.id] ?: 0
                        )
                    }
                }
            }
        }

    override fun observeMeetingDetail(meetingId: String): Flow<MeetingDetail?> =
        authUidFlow().flatMapLatest { uid ->
            if (uid == null) {
                flowOf(null)
            } else {
                val user = firestore.collection(USERS).document(uid)
                val meetingRef = user.collection(MEETINGS).document(meetingId)
                combine(
                    meetingRef.snapshotsFlow(),
                    user.collection(FOLDERS).snapshotsFlow(),
                    meetingRef.collection(TRANSCRIPT_LINES).orderBy("startSeconds").snapshotsFlow(),
                    user.collection(ACTION_ITEMS).whereEqualTo("meetingId", meetingId).snapshotsFlow(),
                    user.collection(CALENDAR_EVENTS).whereEqualTo("meetingId", meetingId).snapshotsFlow()
                ) { meetingSnap, foldersSnap, transcriptSnap, itemsSnap, eventsSnap ->
                    if (!meetingSnap.exists()) return@combine null
                    val meetingDto = meetingSnap.toMeetingDto()
                    val folder = meetingDto.folderId?.let { folderId ->
                        foldersSnap.documents.firstOrNull { it.id == folderId }?.toFolderDto()
                    }
                    val actionItems = itemsSnap.documents
                        .map { it.toActionItemDto() }
                        .sortedBy { it.createdAt?.seconds ?: 0L }
                    val suggestedEvents = eventsSnap.documents
                        .map { it.toCalendarEventDto().toDomain() }
                        .sortedBy { it.startsAt }

                    MeetingDetail(
                        meeting = meetingDto.toDomain(
                            folder = folder,
                            pendingActionItems = actionItems.count { !it.done }
                        ),
                        transcript = transcriptSnap.documents.map { it.toTranscriptLineDto().toDomain() },
                        actionItems = actionItems.map { it.toDomain() },
                        suggestedEvents = suggestedEvents
                    )
                }
            }
        }

    override fun observeFolders(): Flow<List<Folder>> =
        authUidFlow().flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                val user = firestore.collection(USERS).document(uid)
                combine(
                    user.collection(FOLDERS).orderBy("createdAt").snapshotsFlow(),
                    user.collection(MEETINGS).snapshotsFlow()
                ) { foldersSnap, meetingsSnap ->
                    val countByFolder = meetingsSnap.documents
                        .mapNotNull { it.getString("folderId") }
                        .groupingBy { it }
                        .eachCount()

                    foldersSnap.documents.map { doc ->
                        val dto = doc.toFolderDto()
                        dto.toDomain(meetingCount = countByFolder[dto.id] ?: 0)
                    }
                }
            }
        }

    override fun observeUpcomingEvents(): Flow<List<CalendarEvent>> =
        authUidFlow().flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                firestore.collection(USERS).document(uid)
                    .collection(CALENDAR_EVENTS)
                    .whereGreaterThanOrEqualTo("endsAt", Timestamp.now())
                    .orderBy("endsAt")
                    .snapshotsFlow()
                    .map { snapshot ->
                        snapshot.documents
                            .map { it.toCalendarEventDto().toDomain() }
                            .sortedBy { it.startsAt }
                    }
            }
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

    override suspend fun setCalendarEventAutoRecord(
        eventId: String,
        autoRecord: Boolean
    ): Result<Unit> = suspendRunCatching {
        require(eventId.isNotBlank()) { "Mã sự kiện lịch không hợp lệ" }
        userDoc().collection(CALENDAR_EVENTS).document(eventId)
            .update("autoRecord", autoRecord)
            .await()
        Unit
    }.mapDataFailure()

    override suspend fun updateMeetingInfo(
        meetingId: String,
        title: String,
        summary: String
    ): Result<Unit> = suspendRunCatching {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Tiêu đề cuộc họp không được để trống" }
        val cleanSummary = summary.trim()
        userDoc().collection(MEETINGS).document(meetingId)
            .set(
                mapOf(
                    "title" to cleanTitle,
                    "recordingTitle" to cleanTitle,
                    "summary" to cleanSummary
                ),
                SetOptions.merge()
            ).await()
        Unit
    }.mapDataFailure()

    override suspend fun addActionItem(
        meetingId: String,
        content: String,
        assignee: String,
        dueDate: LocalDate?
    ): Result<ActionItem> = suspendRunCatching {
        val cleanContent = content.trim()
        require(cleanContent.isNotEmpty()) { "Nội dung công việc không được để trống" }
        val cleanAssignee = assignee.trim().ifBlank { DEFAULT_ASSIGNEE }
        val docRef = userDoc().collection(ACTION_ITEMS).document()
        docRef.set(
            mapOf(
                "meetingId" to meetingId,
                "content" to cleanContent,
                "assignee" to cleanAssignee,
                "dueDate" to dueDate?.toString(),
                "done" to false,
                "createdAt" to Timestamp.now()
            )
        ).await()
        ActionItem(
            id = docRef.id,
            content = cleanContent,
            assignee = cleanAssignee,
            dueDate = dueDate,
            done = false
        )
    }.mapDataFailure()

    override suspend fun deleteActionItem(actionItemId: String): Result<Unit> =
        suspendRunCatching {
            require(actionItemId.isNotBlank()) { "Mã công việc không hợp lệ" }
            userDoc().collection(ACTION_ITEMS).document(actionItemId).delete().await()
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

    override suspend fun deleteMeeting(meetingId: String): Result<Unit> = suspendRunCatching {
        val user = userDoc()
        val meetingRef = user.collection(MEETINGS).document(meetingId)
        val transcriptCol = meetingRef.collection(TRANSCRIPT_LINES)
        val actionItemsCol = user.collection(ACTION_ITEMS)
        val eventsCol = user.collection(CALENDAR_EVENTS)

        val (lines, items, events) = coroutineScope {
            val linesTask = async { transcriptCol.get().await() }
            val itemsTask = async { actionItemsCol.whereEqualTo("meetingId", meetingId).get().await() }
            val eventsTask = async { eventsCol.whereEqualTo("meetingId", meetingId).get().await() }
            Triple(linesTask.await(), itemsTask.await(), eventsTask.await())
        }

        val operations = mutableListOf<WriteBatch.() -> Unit>()
        lines.documents.forEach { doc -> operations += { delete(doc.reference) } }
        items.documents.forEach { doc -> operations += { delete(doc.reference) } }
        events.documents.forEach { doc -> operations += { delete(doc.reference) } }
        operations += { delete(meetingRef) }

        operations.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { op -> batch.op() }
            batch.commit().await()
        }
        Unit
    }.mapDataFailure()

    override suspend fun createFolder(name: String, colorHex: String): Result<Folder> =
        suspendRunCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Tên thư mục không được để trống" }
            val cleanColor = colorHex.trim().ifBlank { DEFAULT_FOLDER_COLOR }
            val docRef = userDoc().collection(FOLDERS).document()
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "color" to cleanColor,
                    "createdAt" to Timestamp.now()
                )
            ).await()
            Folder(
                id = docRef.id,
                name = cleanName,
                colorHex = cleanColor,
                meetingCount = 0
            )
        }.mapDataFailure()

    override suspend fun deleteFolder(folderId: String): Result<Unit> =
        suspendRunCatching {
            val user = userDoc()
            val meetingsInFolder = user.collection(MEETINGS)
                .whereEqualTo("folderId", folderId)
                .get()
                .await()

            val operations = mutableListOf<WriteBatch.() -> Unit>()
            meetingsInFolder.documents.forEach { doc ->
                operations += { update(doc.reference, "folderId", FieldValue.delete()) }
            }
            operations += { delete(user.collection(FOLDERS).document(folderId)) }

            operations.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { op -> batch.op() }
                batch.commit().await()
            }
            Unit
        }.mapDataFailure()

    override suspend fun assignMeetingFolder(meetingId: String, folderId: String?): Result<Unit> =
        suspendRunCatching {
            val meetingRef = userDoc().collection(MEETINGS).document(meetingId)
            val cleanFolderId = folderId?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanFolderId == null) {
                meetingRef.update("folderId", FieldValue.delete()).await()
            } else {
                meetingRef.set(mapOf("folderId" to cleanFolderId), SetOptions.merge()).await()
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
        const val DEFAULT_FOLDER_COLOR = "#5B5FEF"
        const val DEFAULT_ASSIGNEE = "Chưa giao"
    }
}
