package com.team7.meetmind.data.repository

import android.content.Context
import android.media.MediaPlayer
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.team7.meetmind.domain.error.AuthException
import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.repository.SavedRecordingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class SavedRecordingRepositoryImpl(
    context: Context,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : SavedRecordingRepository {
    private val appContext = context.applicationContext
    private val mutablePlayingId = MutableStateFlow<String?>(null)
    override val playingMeetingId: StateFlow<String?> = mutablePlayingId.asStateFlow()
    private var player: MediaPlayer? = null

    private fun authUidFlow(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override fun observeRecordings(): Flow<List<SavedRecording>> =
        authUidFlow().flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList()) else observeUserRecordings(uid)
        }

    override fun hasLocalAudio(meetingId: String): Boolean {
        if (meetingId.isBlank()) return false
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        return file.isFile && file.length() > 0L
    }

    override fun observeRecording(meetingId: String): Flow<SavedRecording?> =
        if (meetingId.isBlank()) {
            flowOf(null)
        } else {
            observeRecordings()
                .map { records -> records.firstOrNull { it.meetingId == meetingId } }
                .distinctUntilChanged()
        }

    private fun observeUserRecordings(uid: String): Flow<List<SavedRecording>> = callbackFlow {
        val listener: ListenerRegistration = firestore.collection("users").document(uid).collection("meetings")
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error)
                else if (snapshot != null) {
                    val existingFiles = File(appContext.filesDir, "recordings")
                    val records = snapshot.documents.mapNotNull { doc ->
                        if (doc.getString("status") != "SAVED") return@mapNotNull null
                        val fileName = doc.getString("audioFileName") ?: return@mapNotNull null
                        val expectedFileName = "${doc.id}.m4a"
                        if (fileName != expectedFileName) return@mapNotNull null
                        val file = File(existingFiles, expectedFileName)
                        val hasLocalAudio = file.isFile && file.length() > 0L
                        val startedAt = doc.getTimestamp("startedAt")?.toDate()?.time ?: doc.getLong("startedAt") ?: 0L
                        val title = doc.getString("title")?.takeIf { it.isNotBlank() }
                            ?: doc.getString("recordingTitle")?.takeIf { it.isNotBlank() }
                            ?: "Bản ghi ${Date(startedAt)}"
                        val isAnalyzed = doc.getTimestamp("analyzedAt") != null ||
                            !doc.getString("summary").isNullOrBlank()
                        SavedRecording(
                            meetingId = doc.id,
                            title = title,
                            audioFileName = fileName,
                            durationSeconds = (doc.getLong("durationSeconds") ?: 0L).toInt(),
                            startedAtMillis = startedAt,
                            fileSizeBytes = if (hasLocalAudio) file.length() else 0L,
                            hasLocalAudio = hasLocalAudio,
                            isAnalyzed = isAnalyzed
                        )
                    }.sortedByDescending { it.startedAtMillis }
                    trySend(records)
                }
            }
        awaitClose { listener.remove() }
    }

    override suspend fun save(result: RecordingResult) {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        val expectedName = "${result.meetingId}.m4a"
        val file = File(File(appContext.filesDir, "recordings"), expectedName)
        check(file.isFile && file.length() > 0) { "Không tìm thấy file ghi âm trên thiết bị" }
        val defaultTitle = "Bản ghi ${Date(result.startedAtMillis)}"
        // Không gọi .await() để offline-first: Firestore ghi ngay vào cache cục bộ và tự đồng bộ khi có mạng.
        firestore.collection("users").document(uid).collection("meetings").document(result.meetingId)
            .set(
                mapOf(
                    "title" to defaultTitle,
                    "recordingTitle" to defaultTitle,
                    "audioFileName" to expectedName,
                    "durationSeconds" to result.durationSeconds,
                    "startedAt" to Timestamp(Date(result.startedAtMillis)),
                    "status" to "SAVED"
                ),
                SetOptions.merge()
            )
    }

    override suspend fun rename(meetingId: String, title: String) {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Tên bản ghi không được để trống" }
        firestore.collection("users").document(uid).collection("meetings").document(meetingId)
            .update(
                mapOf(
                    "title" to cleanTitle,
                    "recordingTitle" to cleanTitle
                )
            ).await()
    }

    override suspend fun delete(meetingId: String) {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        if (mutablePlayingId.value == meetingId) stopPlayback()
        val doc = firestore.collection("users").document(uid).collection("meetings").document(meetingId)
        doc.update(
            mapOf(
                "audioFileName" to FieldValue.delete(),
                "status" to FieldValue.delete(),
                "recordingTitle" to FieldValue.delete()
            )
        ).await()
        if (file.exists() && !file.delete()) error("Không thể xóa file ghi âm")
    }

    override fun deleteLocalAudio(meetingId: String) {
        if (mutablePlayingId.value == meetingId) stopPlayback()
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        if (file.exists()) {
            runCatching { file.delete() }
        }
    }

    override fun play(meetingId: String) {
        stopPlayback()
        if (!hasLocalAudio(meetingId)) return
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        runCatching {
            MediaPlayer().also { media ->
                player = media
                media.setDataSource(file.absolutePath)
                media.setOnPreparedListener { prepared ->
                    if (player === prepared) {
                        prepared.start()
                        mutablePlayingId.value = meetingId
                    }
                }
                media.setOnCompletionListener { stopPlayback() }
                media.setOnErrorListener { _, _, _ -> stopPlayback(); true }
                media.prepareAsync()
            }
        }.onFailure { stopPlayback() }
    }

    override fun stopPlayback() {
        val active = player
        player = null
        mutablePlayingId.value = null
        active?.let { media ->
            media.setOnPreparedListener(null)
            media.setOnCompletionListener(null)
            media.setOnErrorListener(null)
            runCatching { media.stop() }
            runCatching { media.release() }
        }
    }
}
