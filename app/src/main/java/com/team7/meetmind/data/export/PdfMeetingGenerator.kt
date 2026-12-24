package com.team7.meetmind.data.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.team7.meetmind.domain.model.MeetingDetail
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object PdfMeetingGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_HORIZONTAL = 44f
    private const val MARGIN_TOP = 48f
    private const val MARGIN_BOTTOM = 52f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_HORIZONTAL * 2f
    private const val CONTENT_BOTTOM = PAGE_HEIGHT - MARGIN_BOTTOM

    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val timeOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dateOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun generate(
        detail: MeetingDetail,
        outputFile: File,
        zone: ZoneId = ZoneId.systemDefault()
    ) {
        val meeting = detail.meeting
        val pdfDocument = PdfDocument()

        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(79, 70, 229)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 24, 27)
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(82, 82, 91)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(39, 39, 42)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(39, 39, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val speakerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(67, 56, 202)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(113, 113, 122)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 228, 231)
            strokeWidth = 0.9f
        }

        val writer = PdfPageWriter(
            pdfDocument = pdfDocument,
            footerPaint = footerPaint,
            dividerPaint = dividerPaint
        )

        try {
            writer.drawTextBlock("MEETMIND · BIÊN BẢN CUỘC HỌP", brandPaint, spacingAfter = 6f)
            writer.drawTextBlock(
                meeting.title.ifBlank { "Cuộc họp chưa đặt tên" },
                titlePaint,
                spacingAfter = 8f
            )

            val startedAtText = meeting.startedAt.atZone(zone).format(dateTimeFormatter)
            val folderText = meeting.folderName?.takeIf { it.isNotBlank() } ?: "Chưa phân loại"
            val metaLines = buildList {
                add("Thời gian: $startedAtText · Thời lượng: ${formatDurationVi(meeting.durationSeconds)} · Thư mục: $folderText")
                if (meeting.participants.isNotEmpty()) {
                    add("Người tham gia: ${meeting.participants.joinToString(", ")}")
                }
                if (meeting.tags.isNotEmpty()) {
                    add("Thẻ: ${meeting.tags.joinToString(", ") { "#$it" }}")
                }
            }
            metaLines.forEachIndexed { index, line ->
                writer.drawTextBlock(
                    line,
                    metaPaint,
                    spacingAfter = if (index == metaLines.lastIndex) 12f else 3f
                )
            }
            writer.drawDivider(spacingAfter = 14f)

            writer.ensureSpace(44f)
            writer.drawTextBlock("1. Tóm tắt bởi AI", headingPaint, spacingAfter = 6f)
            writer.drawTextBlock(
                meeting.summary.ifBlank { "Chưa có tóm tắt cho cuộc họp này." },
                bodyPaint,
                spacingAfter = 14f
            )

            writer.ensureSpace(44f)
            writer.drawTextBlock("2. Việc cần làm", headingPaint, spacingAfter = 6f)
            if (detail.actionItems.isEmpty()) {
                writer.drawTextBlock("Không có việc cần làm.", metaPaint, spacingAfter = 14f)
            } else {
                detail.actionItems.forEachIndexed { index, item ->
                    val status = if (item.done) "[x]" else "[ ]"
                    val assignee = item.assignee.ifBlank { "Chưa giao" }
                    val due = item.dueDate?.format(dateOnlyFormatter) ?: "không có hạn"
                    writer.drawTextBlock(
                        "${index + 1}. $status ${item.content}",
                        bodyPaint,
                        indent = 6f,
                        spacingAfter = 2f
                    )
                    writer.drawTextBlock(
                        "Phụ trách: $assignee · Hạn: $due",
                        metaPaint,
                        indent = 20f,
                        spacingAfter = 7f
                    )
                }
                writer.addSpace(7f)
            }

            if (detail.suggestedEvents.isNotEmpty()) {
                writer.ensureSpace(44f)
                writer.drawTextBlock("3. Lịch hẹn đề xuất", headingPaint, spacingAfter = 6f)
                detail.suggestedEvents.forEachIndexed { index, event ->
                    val startZoned = event.startsAt.atZone(zone)
                    val endZoned = event.endsAt.atZone(zone)
                    val range = "${startZoned.format(dateTimeFormatter)} - ${endZoned.format(timeOnlyFormatter)}"
                    writer.drawTextBlock(
                        "${index + 1}. ${event.title}",
                        bodyPaint,
                        indent = 6f,
                        spacingAfter = 2f
                    )
                    writer.drawTextBlock(
                        if (event.description.isNotBlank()) "$range · ${event.description}" else range,
                        metaPaint,
                        indent = 20f,
                        spacingAfter = 7f
                    )
                }
                writer.addSpace(7f)
            }

            val transcriptSectionNumber = if (detail.suggestedEvents.isNotEmpty()) 4 else 3
            writer.ensureSpace(44f)
            writer.drawTextBlock(
                "$transcriptSectionNumber. Transcript cuộc họp",
                headingPaint,
                spacingAfter = 6f
            )
            if (detail.transcript.isEmpty()) {
                writer.drawTextBlock("Chưa có transcript.", metaPaint, spacingAfter = 8f)
            } else {
                detail.transcript.forEach { line ->
                    val speaker = line.speaker.ifBlank { "Người nói" }
                    writer.ensureSpace(28f)
                    writer.drawTextBlock(
                        "[${formatClock(line.startSeconds)}] $speaker:",
                        speakerPaint,
                        spacingAfter = 2f
                    )
                    writer.drawTextBlock(
                        line.text,
                        bodyPaint,
                        indent = 12f,
                        spacingAfter = 8f
                    )
                }
            }

            writer.finishCurrentPage()
            FileOutputStream(outputFile).use { stream ->
                pdfDocument.writeTo(stream)
            }
        } finally {
            pdfDocument.close()
        }
    }

    private class PdfPageWriter(
        private val pdfDocument: PdfDocument,
        private val footerPaint: TextPaint,
        private val dividerPaint: Paint
    ) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var currentY = MARGIN_TOP

        init {
            startNewPage()
        }

        fun ensureSpace(neededHeight: Float) {
            if (currentY + neededHeight > CONTENT_BOTTOM && currentY > MARGIN_TOP) {
                startNewPage()
            }
        }

        fun addSpace(height: Float) {
            currentY = (currentY + height).coerceAtMost(CONTENT_BOTTOM)
        }

        fun drawDivider(spacingAfter: Float) {
            ensureSpace(spacingAfter + 2f)
            val canvas = currentPage!!.canvas
            canvas.drawLine(
                MARGIN_HORIZONTAL,
                currentY,
                PAGE_WIDTH - MARGIN_HORIZONTAL,
                currentY,
                dividerPaint
            )
            currentY += spacingAfter
        }

        fun drawTextBlock(
            text: String,
            paint: TextPaint,
            indent: Float = 0f,
            spacingAfter: Float = 6f
        ) {
            val safeText = text.ifEmpty { " " }
            val layoutWidth = (CONTENT_WIDTH - indent).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder
                .obtain(safeText, 0, safeText.length, paint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .setIncludePad(false)
                .build()

            val drawX = MARGIN_HORIZONTAL + indent
            var lineIndex = 0
            while (lineIndex < layout.lineCount) {
                val lineTop = layout.getLineTop(lineIndex)
                val lineBottom = layout.getLineBottom(lineIndex)
                val lineHeight = (lineBottom - lineTop).coerceAtLeast(1)

                if (currentY + lineHeight > CONTENT_BOTTOM && currentY > MARGIN_TOP) {
                    startNewPage()
                }

                val availableHeight = (CONTENT_BOTTOM - currentY).coerceAtLeast(lineHeight.toFloat())
                var endLine = lineIndex
                while (endLine + 1 < layout.lineCount) {
                    val nextBottom = layout.getLineBottom(endLine + 1)
                    if (nextBottom - lineTop <= availableHeight) {
                        endLine++
                    } else {
                        break
                    }
                }

                val sliceBottom = layout.getLineBottom(endLine)
                val sliceHeight = (sliceBottom - lineTop).coerceAtLeast(lineHeight)
                val canvas = currentPage!!.canvas

                canvas.save()
                canvas.clipRect(drawX, currentY, drawX + layoutWidth, currentY + sliceHeight)
                canvas.translate(drawX, currentY - lineTop)
                layout.draw(canvas)
                canvas.restore()

                currentY += sliceHeight
                lineIndex = endLine + 1
            }

            currentY += spacingAfter
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val canvas = page.canvas
            val footerText = "MeetMind · Trang $pageNumber"
            canvas.drawText(
                footerText,
                MARGIN_HORIZONTAL,
                PAGE_HEIGHT - 24f,
                footerPaint
            )
            pdfDocument.finishPage(page)
            currentPage = null
        }

        private fun startNewPage() {
            if (currentPage != null) {
                finishCurrentPage()
            }
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = pdfDocument.startPage(pageInfo)
            currentY = MARGIN_TOP
        }
    }

    private fun formatDurationVi(totalSeconds: Int): String = when {
        totalSeconds <= 0 -> "0 giây"
        totalSeconds < 60 -> "$totalSeconds giây"
        totalSeconds % 60 == 0 -> "${totalSeconds / 60} phút"
        else -> "${totalSeconds / 60} phút ${totalSeconds % 60} giây"
    }

    private fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "%02d:%02d".format(safe / 60, safe % 60)
    }
}
