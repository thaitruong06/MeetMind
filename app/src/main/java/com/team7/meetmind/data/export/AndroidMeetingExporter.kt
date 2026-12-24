package com.team7.meetmind.data.export

import android.content.Context
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.ExportFormat
import com.team7.meetmind.domain.model.ExportedFile
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.MeetingExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class AndroidMeetingExporter(
    context: Context
) : MeetingExporter {

    private val appContext = context.applicationContext

    override suspend fun export(
        detail: MeetingDetail,
        format: ExportFormat
    ): Result<ExportedFile> = suspendRunCatching {
        withContext(Dispatchers.IO) {
            val exportDir = File(appContext.cacheDir, EXPORTS_DIR).apply {
                if (!exists()) mkdirs()
            }
            cleanupOldExports(exportDir)

            val fileName = buildFileName(detail.meeting.title, format)
            val outputFile = File(exportDir, fileName)

            when (format) {
                ExportFormat.TXT -> {
                    val content = TxtMeetingFormatter.formatFullMinutes(detail)
                    outputFile.writeText(content, Charsets.UTF_8)
                }
                ExportFormat.PDF -> {
                    PdfMeetingGenerator.generate(detail, outputFile)
                }
                ExportFormat.DOCX -> {
                    DocxMeetingGenerator.generate(detail, outputFile)
                }
            }

            check(outputFile.isFile && outputFile.length() > 0L) {
                "Không tạo được file xuất biên bản"
            }

            ExportedFile(
                path = outputFile.absolutePath,
                fileName = outputFile.name,
                mimeType = format.mimeType,
                format = format
            )
        }
    }

    override fun buildShareSummary(detail: MeetingDetail): String =
        TxtMeetingFormatter.formatShareSummary(detail)

    private fun cleanupOldExports(dir: File) {
        val cutoff = System.currentTimeMillis() - EXPORT_RETENTION_MILLIS
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    private fun buildFileName(title: String, format: ExportFormat): String {
        val sanitized = title
            .replace(INVALID_FILE_CHARS_REGEX, " ")
            .trim()
            .replace(WHITESPACE_REGEX, "_")
            .take(MAX_TITLE_LENGTH)
            .ifBlank { DEFAULT_FILE_PREFIX }
        val stamp = LocalDateTime.now().format(FILE_TIMESTAMP_FORMAT)
        return "${sanitized}_${stamp}.${format.extension}"
    }

    private companion object {
        const val EXPORTS_DIR = "exports"
        const val DEFAULT_FILE_PREFIX = "Bien_ban_cuoc_hop"
        const val MAX_TITLE_LENGTH = 48
        const val EXPORT_RETENTION_MILLIS = 24L * 60L * 60L * 1000L
        val INVALID_FILE_CHARS_REGEX = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")
        val WHITESPACE_REGEX = Regex("""\s+""")
        val FILE_TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
    }
}
