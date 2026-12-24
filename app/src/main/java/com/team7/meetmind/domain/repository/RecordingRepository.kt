package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.RecordingSession
import kotlinx.coroutines.flow.StateFlow

interface RecordingRepository {
    val session: StateFlow<RecordingSession>
    fun start()
    fun pauseOrResume()
    fun stop()
    fun consumeResult()
}
