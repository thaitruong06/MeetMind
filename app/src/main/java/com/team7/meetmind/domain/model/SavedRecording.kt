package com.team7.meetmind.domain.model

data class SavedRecording(
    val meetingId: String,
    val title: String,
    val audioFileName: String,
    val durationSeconds: Int,
    val startedAtMillis: Long,
    val fileSizeBytes: Long,
    val hasLocalAudio: Boolean = true,
    val isAnalyzed: Boolean = false
)
