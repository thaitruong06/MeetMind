package com.team7.meetmind.data.recording

import com.team7.meetmind.domain.model.RecordingSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object RecordingSessionStore {
    private val mutable = MutableStateFlow(RecordingSession())
    val state = mutable.asStateFlow()
    fun update(transform: (RecordingSession) -> RecordingSession) { mutable.value = transform(mutable.value) }
}
