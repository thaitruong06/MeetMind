package com.team7.meetmind

import com.google.firebase.Timestamp
import com.team7.meetmind.data.mapper.toDomain
import com.team7.meetmind.data.remote.dto.ActionItemDto
import com.team7.meetmind.data.remote.dto.CalendarEventDto
import com.team7.meetmind.data.remote.dto.FolderDto
import com.team7.meetmind.data.remote.dto.MeetingDto
import com.team7.meetmind.data.remote.dto.TranscriptLineDto
import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.TranscriptLine
import com.team7.meetmind.presentation.model.toUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class MeetingMappersTest {

    @Test
    fun meetingDtoMapsWithAndWithoutFolder() {
        val started = Timestamp(1_767_000_000L, 0)
        val folder = FolderDto(id = "f1", name = "Sản phẩm", color = "#5B5FEF")
        val dto = MeetingDto(
            id = "m1",
            title = "Họp Sprint 12",
            summary = "Chốt scope phát hành.",
            startedAt = started,
            durationSeconds = 900,
            tags = listOf("sprint", "release"),
            participants = listOf("AN", "BM"),
            folderId = "f1"
        )

        val withFolder = dto.toDomain(folder = folder, pendingActionItems = 3)
        assertEquals("m1", withFolder.id)
        assertEquals("Họp Sprint 12", withFolder.title)
        assertEquals("Chốt scope phát hành.", withFolder.summary)
        assertEquals(started.toInstant(), withFolder.startedAt)
        assertEquals(900, withFolder.durationSeconds)
        assertEquals("f1", withFolder.folderId)
        assertEquals("Sản phẩm", withFolder.folderName)
        assertEquals("#5B5FEF", withFolder.folderColorHex)
        assertEquals(listOf("sprint", "release"), withFolder.tags)
        assertEquals(listOf("AN", "BM"), withFolder.participants)
        assertEquals(3, withFolder.pendingActionItems)

        val withoutFolder = dto.copy(folderId = null).toDomain(folder = null, pendingActionItems = 0)
        assertNull(withoutFolder.folderId)
        assertNull(withoutFolder.folderName)
        assertNull(withoutFolder.folderColorHex)
        assertEquals(0, withoutFolder.pendingActionItems)
    }

    @Test
    fun actionItemDtoParsesValidInvalidAndNullDueDate() {
        val base = ActionItemDto(
            id = "a1",
            meetingId = "m1",
            content = "Gửi báo cáo",
            assignee = "Lan",
            dueDate = "2026-12-30",
            done = true,
            createdAt = null
        )

        val valid = base.toDomain()
        assertEquals(LocalDate.of(2026, 12, 30), valid.dueDate)
        assertTrue(valid.done)
        assertEquals("Lan", valid.assignee)

        val invalid = base.copy(dueDate = "not-a-date").toDomain()
        assertNull(invalid.dueDate)

        val missing = base.copy(dueDate = null).toDomain()
        assertNull(missing.dueDate)
    }

    @Test
    fun transcriptFolderAndCalendarDtosMapAccurately() {
        val line = TranscriptLineDto(
            id = "t1",
            speaker = "Minh",
            startSeconds = 125,
            text = "Chúng ta ưu tiên bản vá Android."
        ).toDomain()
        assertEquals("t1", line.id)
        assertEquals("Minh", line.speaker)
        assertEquals(125, line.startSeconds)
        assertEquals("Chúng ta ưu tiên bản vá Android.", line.text)

        val folder = FolderDto(id = "f2", name = "Học tập", color = "#2E9E6B").toDomain(meetingCount = 7)
        assertEquals("f2", folder.id)
        assertEquals("Học tập", folder.name)
        assertEquals("#2E9E6B", folder.colorHex)
        assertEquals(7, folder.meetingCount)

        val start = Timestamp(1_767_000_000L, 0)
        val end = Timestamp(1_767_003_600L, 0)
        val event = CalendarEventDto(
            id = "e1",
            title = "Review demo",
            startsAt = start,
            endsAt = end,
            autoRecord = true,
            description = "Phòng 302",
            meetingId = "m1"
        ).toDomain()
        assertEquals("e1", event.id)
        assertEquals("Review demo", event.title)
        assertEquals(start.toInstant(), event.startsAt)
        assertEquals(end.toInstant(), event.endsAt)
        assertTrue(event.autoRecord)
        assertEquals("Phòng 302", event.description)
        assertEquals("m1", event.meetingId)
    }

    @Test
    fun meetingToUiFormatsFallbackFolderDurationAndRelativeDates() {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val todayInstant = now.withHour(9).withMinute(15).withSecond(0).withNano(0).toInstant()
        val yesterdayInstant = now.minusDays(1).withHour(14).withMinute(5).withSecond(0).withNano(0).toInstant()

        val shortToday = Meeting(
            id = "m1",
            title = "Quick Sync",
            summary = "Tóm tắt ngắn",
            startedAt = todayInstant,
            durationSeconds = 45,
            folderId = null,
            folderName = null,
            folderColorHex = null,
            tags = emptyList(),
            participants = listOf("AB"),
            pendingActionItems = 1
        ).toUi()
        assertEquals("Chưa phân loại", shortToday.folder)
        assertEquals("45 giây", shortToday.durationLabel)
        assertEquals("Hôm nay, 09:15", shortToday.dateLabel)

        val minutesYesterday = Meeting(
            id = "m2",
            title = "Planning",
            summary = "",
            startedAt = yesterdayInstant,
            durationSeconds = 300,
            folderId = "f1",
            folderName = "Dự án",
            folderColorHex = null,
            tags = emptyList(),
            participants = emptyList(),
            pendingActionItems = 0
        ).toUi()
        assertEquals("Dự án", minutesYesterday.folder)
        assertEquals("5 phút", minutesYesterday.durationLabel)
        assertEquals("Hôm qua, 14:05", minutesYesterday.dateLabel)
    }

    @Test
    fun transcriptActionAndCalendarToUiFormatLabelsCorrectly() {
        val earlyLine = TranscriptLine(id = "t1", speaker = "An", startSeconds = 5, text = "Xin chào").toUi()
        val laterLine = TranscriptLine(id = "t2", speaker = "Bình", startSeconds = 750, text = "Tiếp theo").toUi()
        assertEquals("00:05", earlyLine.timeLabel)
        assertEquals("12:30", laterLine.timeLabel)

        val incomplete = ActionItem(
            id = "a1",
            content = "Hoàn thiện tài liệu",
            assignee = "   ",
            dueDate = null,
            done = false
        ).toUi()
        assertEquals("Chưa giao", incomplete.assignee)
        assertEquals("không có hạn", incomplete.dueLabel)

        val dated = ActionItem(
            id = "a2",
            content = "Đẩy bản build",
            assignee = "Nam",
            dueDate = LocalDate.of(2026, 12, 30),
            done = true
        ).toUi()
        assertEquals("Nam", dated.assignee)
        assertEquals("30/12/2026", dated.dueLabel)
        assertTrue(dated.done)

        val zone = ZoneId.systemDefault()
        val start = Instant.parse("2026-12-30T07:00:00Z")
        val end = Instant.parse("2026-12-30T08:30:00Z")
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val expectedRange = "${start.atZone(zone).format(timeFmt)} - ${end.atZone(zone).format(timeFmt)}"

        val eventUi = CalendarEvent(
            id = "e1",
            title = "Demo cuối kỳ",
            startsAt = start,
            endsAt = end,
            autoRecord = true,
            description = "Hội trường A"
        ).toUi()
        assertEquals(expectedRange, eventUi.timeLabel)
        assertTrue(eventUi.dateLabel.isNotBlank())
        assertTrue(eventUi.dateLabel.first().isUpperCase())
        assertEquals("Hội trường A", eventUi.description)
    }
}
