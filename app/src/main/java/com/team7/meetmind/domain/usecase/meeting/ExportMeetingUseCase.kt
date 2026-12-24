package com.team7.meetmind.domain.usecase.meeting

import com.team7.meetmind.domain.model.ExportFormat
import com.team7.meetmind.domain.model.ExportedFile
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingExporter

class ExportMeetingUseCase(
    private val meetingExporter: MeetingExporter
) {
    suspend operator fun invoke(
        detail: MeetingDetail,
        format: ExportFormat
    ): Result<ExportedFile> = meetingExporter.export(detail, format)

    fun buildShareSummary(detail: MeetingDetail): String =
        meetingExporter.buildShareSummary(detail)
}
