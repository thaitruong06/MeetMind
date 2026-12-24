package com.team7.meetmind.data.recording

import com.team7.meetmind.domain.model.RecordingSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object RecordingSessionStore {
    private val mutable = MutableStateFlow(RecordingSession())
    val state = mutable.asStateFlow()
    fun update(transform: (RecordingSession) -> RecordingSession) { mutable.update(transform) }
    fun clearResult() {
        mutable.update { it.copy(result = null, errorMessage = null) }
    }
}
