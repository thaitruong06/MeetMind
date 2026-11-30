package com.team7.meetmind.domain.model

data class RecordingSession(
    val meetingId: String? = null,
    val startedAtMillis: Long = 0L,
    val elapsedSeconds: Int = 0,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val amplitudes: List<Float> = emptyList(),
    val errorMessage: String? = null,
    val result: RecordingResult? = null
)

data class RecordingResult(
    val meetingId: String,
    val fileName: String,
    val localFilePath: String,
    val durationSeconds: Int,
    val fileSizeBytes: Long,
    val startedAtMillis: Long
)
