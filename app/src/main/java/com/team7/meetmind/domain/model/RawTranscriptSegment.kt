package com.team7.meetmind.domain.model

/**
 * Một đoạn văn bản thô được nhận diện offline từ file ghi âm (trước khi đưa cho AI
 * chuẩn hóa dấu câu, thuật ngữ và tóm tắt).
 */
data class RawTranscriptSegment(
    val startSeconds: Int,
    val endSeconds: Int,
    val text: String
)
