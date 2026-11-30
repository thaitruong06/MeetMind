package com.team7.meetmind.data.repository

import android.content.Context
import android.media.MediaPlayer
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.team7.meetmind.domain.error.AuthException
import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.repository.SavedRecordingRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Date
import com.google.firebase.firestore.ListenerRegistration

class SavedRecordingRepositoryImpl(
    context: Context,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : SavedRecordingRepository {
    private val appContext = context.applicationContext
    private val mutablePlayingId = MutableStateFlow<String?>(null)
    override val playingMeetingId: StateFlow<String?> = mutablePlayingId.asStateFlow()
    private var player: MediaPlayer? = null

    override fun observeRecordings(): Flow<List<SavedRecording>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) { trySend(emptyList()); close(); return@callbackFlow }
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
                        if (!file.isFile) return@mapNotNull null
                        val startedAt = doc.getTimestamp("startedAt")?.toDate()?.time ?: doc.getLong("startedAt") ?: 0L
                        SavedRecording(
                            meetingId = doc.id,
                            title = doc.getString("recordingTitle") ?: "Bản ghi ${Date(startedAt)}",
                            audioFileName = fileName,
                            durationSeconds = (doc.getLong("durationSeconds") ?: 0L).toInt(),
                            startedAtMillis = startedAt,
                            fileSizeBytes = file.length()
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
        firestore.collection("users").document(uid).collection("meetings").document(result.meetingId)
            .set(mapOf(
                "recordingTitle" to "Bản ghi ${Date(result.startedAtMillis)}",
                "audioFileName" to expectedName,
                "durationSeconds" to result.durationSeconds,
                "startedAt" to Timestamp(Date(result.startedAtMillis)),
                "status" to "SAVED"
            ), com.google.firebase.firestore.SetOptions.merge())
    }

    override suspend fun rename(meetingId: String, title: String) {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Tên bản ghi không được để trống" }
        firestore.collection("users").document(uid).collection("meetings").document(meetingId).update("recordingTitle", cleanTitle).await()
    }

    override suspend fun delete(meetingId: String) {
        val uid = auth.currentUser?.uid ?: throw AuthException.NotSignedIn()
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        if (mutablePlayingId.value == meetingId) stopPlayback()
        val doc = firestore.collection("users").document(uid).collection("meetings").document(meetingId)
        doc.update(mapOf(
            "audioFileName" to FieldValue.delete(),
            "durationSeconds" to FieldValue.delete(),
            "startedAt" to FieldValue.delete(),
            "status" to FieldValue.delete(),
            "recordingTitle" to FieldValue.delete()
        )).await()
        if (file.exists() && !file.delete()) error("Không thể xóa file ghi âm")
    }

    override fun play(meetingId: String) {
        stopPlayback()
        val file = File(File(appContext.filesDir, "recordings"), "$meetingId.m4a")
        if (!file.isFile) return
        runCatching {
            MediaPlayer().also { media ->
                player = media
                media.setDataSource(file.absolutePath)
                media.setOnPreparedListener { it.start(); mutablePlayingId.value = meetingId }
                media.setOnCompletionListener { stopPlayback() }
                media.setOnErrorListener { _, _, _ -> stopPlayback(); true }
                media.prepareAsync()
            }
        }.onFailure { stopPlayback() }
    }

    override fun stopPlayback() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        mutablePlayingId.value = null
    }
}
