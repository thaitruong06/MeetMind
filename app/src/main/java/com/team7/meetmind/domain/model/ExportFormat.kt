package com.team7.meetmind.domain.model

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    PDF(
        extension = "pdf",
        mimeType = "application/pdf",
        label = "PDF"
    ),
    DOCX(
        extension = "docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        label = "Word"
    ),
    TXT(
        extension = "txt",
        mimeType = "text/plain",
        label = "TXT"
    )
}

data class ExportedFile(
    val path: String,
    val fileName: String,
    val mimeType: String,
    val format: ExportFormat
)
