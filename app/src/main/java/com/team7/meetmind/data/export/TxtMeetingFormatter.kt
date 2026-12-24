package com.team7.meetmind.data.export

import com.team7.meetmind.domain.model.MeetingDetail
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TxtMeetingFormatter {

    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val timeOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dateOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun formatFullMinutes(
        detail: MeetingDetail,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val meeting = detail.meeting
        val startedAtText = meeting.startedAt.atZone(zone).format(dateTimeFormatter)
        val folderText = meeting.folderName?.takeIf { it.isNotBlank() } ?: "Chưa phân loại"
        val sb = StringBuilder()

        sb.appendLine("BIÊN BẢN CUỘC HỌP — MEETMIND")
        sb.appendLine("==========================================")
        sb.appendLine("Tiêu đề: ${meeting.title.ifBlank { "Cuộc họp chưa đặt tên" }}")
        sb.appendLine("Thời gian: $startedAtText")
        sb.appendLine("Thời lượng: ${formatDurationVi(meeting.durationSeconds)}")
        sb.appendLine("Thư mục: $folderText")
        if (meeting.participants.isNotEmpty()) {
            sb.appendLine("Người tham gia: ${meeting.participants.joinToString(", ")}")
        }
        if (meeting.tags.isNotEmpty()) {
            sb.appendLine("Thẻ: ${meeting.tags.joinToString(", ") { "#$it" }}")
        }

        sb.appendLine()
        sb.appendLine("1. TÓM TẮT NỘI DUNG")
        sb.appendLine("------------------------------------------")
        sb.appendLine(meeting.summary.ifBlank { "Chưa có tóm tắt cho cuộc họp này." })

        sb.appendLine()
        sb.appendLine("2. VIỆC CẦN LÀM")
        sb.appendLine("------------------------------------------")
        if (detail.actionItems.isEmpty()) {
            sb.appendLine("Không có việc cần làm.")
        } else {
            detail.actionItems.forEachIndexed { index, item ->
                val status = if (item.done) "[x]" else "[ ]"
                val assignee = item.assignee.ifBlank { "Chưa giao" }
                val due = item.dueDate?.format(dateOnlyFormatter) ?: "không có hạn"
                sb.appendLine("${index + 1}. $status ${item.content} (Phụ trách: $assignee · Hạn: $due)")
            }
        }

        sb.appendLine()
        sb.appendLine("3. LỊCH HẸN ĐỀ XUẤT")
        sb.appendLine("------------------------------------------")
        if (detail.suggestedEvents.isEmpty()) {
            sb.appendLine("Không có lịch hẹn đề xuất.")
        } else {
            detail.suggestedEvents.forEachIndexed { index, event ->
                val startZoned = event.startsAt.atZone(zone)
                val endZoned = event.endsAt.atZone(zone)
                val range = "${startZoned.format(dateTimeFormatter)} - ${endZoned.format(timeOnlyFormatter)}"
                sb.appendLine("${index + 1}. ${event.title} ($range)")
                if (event.description.isNotBlank()) {
                    sb.appendLine("   ${event.description}")
                }
            }
        }

        sb.appendLine()
        sb.appendLine("4. NỘI DUNG HỘI THOẠI (TRANSCRIPT)")
        sb.appendLine("------------------------------------------")
        if (detail.transcript.isEmpty()) {
            sb.appendLine("Chưa có transcript.")
        } else {
            detail.transcript.forEach { line ->
                val speaker = line.speaker.ifBlank { "Người nói" }
                sb.appendLine("[${formatClock(line.startSeconds)}] $speaker: ${line.text}")
            }
        }

        return sb.toString().trimEnd()
    }

    fun formatShareSummary(
        detail: MeetingDetail,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val meeting = detail.meeting
        val startedAtText = meeting.startedAt.atZone(zone).format(dateTimeFormatter)
        val sb = StringBuilder()

        sb.appendLine(meeting.title.ifBlank { "Biên bản cuộc họp" })
        sb.appendLine("Thời gian: $startedAtText · ${formatDurationVi(meeting.durationSeconds)}")
        sb.appendLine()

        sb.appendLine("Tóm tắt:")
        sb.appendLine(meeting.summary.ifBlank { "Chưa có tóm tắt cho cuộc họp này." })

        if (detail.actionItems.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Việc cần làm:")
            detail.actionItems.forEach { item ->
                val mark = if (item.done) "[x]" else "[ ]"
                val assignee = item.assignee.ifBlank { "Chưa giao" }
                val due = item.dueDate?.format(dateOnlyFormatter) ?: "không có hạn"
                sb.appendLine("- $mark ${item.content} ($assignee · $due)")
            }
        }

        if (detail.suggestedEvents.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Lịch hẹn đề xuất:")
            detail.suggestedEvents.forEach { event ->
                val startZoned = event.startsAt.atZone(zone)
                val endZoned = event.endsAt.atZone(zone)
                val range = "${startZoned.format(dateTimeFormatter)} - ${endZoned.format(timeOnlyFormatter)}"
                sb.appendLine("- ${event.title} ($range)")
            }
        }

        sb.appendLine()
        sb.append("— Trích xuất từ MeetMind")
        return sb.toString()
    }

    internal fun formatDurationVi(totalSeconds: Int): String = when {
        totalSeconds <= 0 -> "0 giây"
        totalSeconds < 60 -> "$totalSeconds giây"
        totalSeconds % 60 == 0 -> "${totalSeconds / 60} phút"
        else -> "${totalSeconds / 60} phút ${totalSeconds % 60} giây"
    }

    internal fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "%02d:%02d".format(safe / 60, safe % 60)
    }
}
