package com.team7.meetmind.data.export

import com.team7.meetmind.domain.model.MeetingDetail
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DocxMeetingGenerator {

    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val timeOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dateOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun generate(
        detail: MeetingDetail,
        outputFile: File,
        zone: ZoneId = ZoneId.systemDefault()
    ) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "word/_rels/document.xml.rels", DOCUMENT_RELS_XML)
            writeZipEntry(zip, "word/styles.xml", STYLES_XML)
            writeZipEntry(zip, "word/document.xml", buildDocumentXml(detail, zone))
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, entryName: String, content: String) {
        val entry = ZipEntry(entryName)
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildDocumentXml(detail: MeetingDetail, zone: ZoneId): String {
        val meeting = detail.meeting
        val startedAtText = meeting.startedAt.atZone(zone).format(dateTimeFormatter)
        val folderText = meeting.folderName?.takeIf { it.isNotBlank() } ?: "Chưa phân loại"
        val body = StringBuilder()

        body.append(styledParagraph("MEETMIND · BIÊN BẢN CUỘC HỌP", "Meta"))
        body.append(styledParagraph(meeting.title.ifBlank { "Cuộc họp chưa đặt tên" }, "Title"))
        body.append(
            styledParagraph(
                "Thời gian: $startedAtText · Thời lượng: ${formatDurationVi(meeting.durationSeconds)} · Thư mục: $folderText",
                "Meta"
            )
        )
        if (meeting.participants.isNotEmpty()) {
            body.append(styledParagraph("Người tham gia: ${meeting.participants.joinToString(", ")}", "Meta"))
        }
        if (meeting.tags.isNotEmpty()) {
            body.append(styledParagraph("Thẻ: ${meeting.tags.joinToString(", ") { "#$it" }}", "Meta"))
        }

        body.append(styledParagraph("1. Tóm tắt bởi AI", "Heading1"))
        appendMultilineParagraphs(
            body,
            meeting.summary.ifBlank { "Chưa có tóm tắt cho cuộc họp này." },
            "Normal"
        )

        body.append(styledParagraph("2. Việc cần làm", "Heading1"))
        if (detail.actionItems.isEmpty()) {
            body.append(styledParagraph("Không có việc cần làm.", "Meta"))
        } else {
            detail.actionItems.forEachIndexed { index, item ->
                val status = if (item.done) "[x]" else "[ ]"
                val assignee = item.assignee.ifBlank { "Chưa giao" }
                val due = item.dueDate?.format(dateOnlyFormatter) ?: "không có hạn"
                body.append(
                    mixedParagraph(
                        boldPrefix = "${index + 1}. $status ",
                        regularText = "${item.content} — Phụ trách: $assignee · Hạn: $due"
                    )
                )
            }
        }

        if (detail.suggestedEvents.isNotEmpty()) {
            body.append(styledParagraph("3. Lịch hẹn đề xuất", "Heading1"))
            detail.suggestedEvents.forEachIndexed { index, event ->
                val startZoned = event.startsAt.atZone(zone)
                val endZoned = event.endsAt.atZone(zone)
                val range = "${startZoned.format(dateTimeFormatter)} - ${endZoned.format(timeOnlyFormatter)}"
                body.append(
                    mixedParagraph(
                        boldPrefix = "${index + 1}. ${event.title} ",
                        regularText = "($range)"
                    )
                )
                if (event.description.isNotBlank()) {
                    body.append(styledParagraph(event.description, "Meta"))
                }
            }
        }

        val transcriptSectionNumber = if (detail.suggestedEvents.isNotEmpty()) 4 else 3
        body.append(styledParagraph("$transcriptSectionNumber. Transcript cuộc họp", "Heading1"))
        if (detail.transcript.isEmpty()) {
            body.append(styledParagraph("Chưa có transcript.", "Meta"))
        } else {
            detail.transcript.forEach { line ->
                val speaker = line.speaker.ifBlank { "Người nói" }
                body.append(
                    mixedParagraph(
                        boldPrefix = "[${formatClock(line.startSeconds)}] $speaker: ",
                        regularText = line.text
                    )
                )
            }
        }

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                <w:body>
                    $body
                    <w:sectPr>
                        <w:pgSz w:w="11906" w:h="16838"/>
                        <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/>
                    </w:sectPr>
                </w:body>
            </w:document>
        """.trimIndent()
    }

    private fun appendMultilineParagraphs(target: StringBuilder, text: String, styleId: String) {
        val lines = text.split('\n')
        lines.forEach { line ->
            target.append(styledParagraph(line, styleId))
        }
    }

    private fun styledParagraph(text: String, styleId: String): String {
        val escaped = escapeXml(text)
        return """<w:p><w:pPr><w:pStyle w:val="$styleId"/></w:pPr><w:r><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>"""
    }

    private fun mixedParagraph(boldPrefix: String, regularText: String): String {
        val escapedPrefix = escapeXml(boldPrefix)
        val escapedBody = escapeXml(regularText)
        return """<w:p><w:pPr><w:pStyle w:val="Normal"/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t xml:space="preserve">$escapedPrefix</w:t></w:r><w:r><w:t xml:space="preserve">$escapedBody</w:t></w:r></w:p>"""
    }

    private fun escapeXml(raw: String): String {
        val sb = StringBuilder(raw.length + 16)
        for (ch in raw) {
            if (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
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

    private val CONTENT_TYPES_XML = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
        </Types>
    """.trimIndent()

    private val ROOT_RELS_XML = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>
    """.trimIndent()

    private val DOCUMENT_RELS_XML = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

    private val STYLES_XML = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
                <w:name w:val="Normal"/>
                <w:pPr><w:spacing w:after="100" w:line="276" w:lineRule="auto"/></w:pPr>
                <w:rPr>
                    <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
                    <w:color w:val="27272A"/>
                    <w:sz w:val="22"/>
                    <w:szCs w:val="22"/>
                </w:rPr>
            </w:style>
            <w:style w:type="paragraph" w:styleId="Title">
                <w:name w:val="Title"/>
                <w:pPr><w:spacing w:before="60" w:after="120"/></w:pPr>
                <w:rPr>
                    <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
                    <w:b/>
                    <w:color w:val="18181B"/>
                    <w:sz w:val="36"/>
                    <w:szCs w:val="36"/>
                </w:rPr>
            </w:style>
            <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="Heading 1"/>
                <w:pPr><w:keepNext/><w:spacing w:before="220" w:after="100"/></w:pPr>
                <w:rPr>
                    <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
                    <w:b/>
                    <w:color w:val="4338CA"/>
                    <w:sz w:val="26"/>
                    <w:szCs w:val="26"/>
                </w:rPr>
            </w:style>
            <w:style w:type="paragraph" w:styleId="Meta">
                <w:name w:val="Meta"/>
                <w:pPr><w:spacing w:after="60"/></w:pPr>
                <w:rPr>
                    <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
                    <w:color w:val="52525B"/>
                    <w:sz w:val="20"/>
                    <w:szCs w:val="20"/>
                </w:rPr>
            </w:style>
        </w:styles>
    """.trimIndent()
}
