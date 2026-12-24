package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.ExportFormat
import com.team7.meetmind.domain.model.ExportedFile
import com.team7.meetmind.domain.model.MeetingDetail

interface MeetingExporter {
    suspend fun export(detail: MeetingDetail, format: ExportFormat): Result<ExportedFile>
    fun buildShareSummary(detail: MeetingDetail): String
}
