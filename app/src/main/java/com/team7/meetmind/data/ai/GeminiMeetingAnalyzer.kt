package com.team7.meetmind.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.AnalyzedActionItem
import com.team7.meetmind.domain.model.AnalyzedCalendarEvent
import com.team7.meetmind.domain.model.AnalyzedTranscriptLine
import com.team7.meetmind.domain.model.GeneratedFlashcard
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.model.RawTranscriptSegment
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Gọi Firebase AI Logic (Gemini Developer API - `gemini-3.5-flash-lite`) để hậu kỳ transcript thô
 * từ Sherpa-ONNX: chuẩn hóa dấu câu/thuật ngữ tiếng Anh, tóm tắt cuộc họp, rút ra việc cần làm
 * và đề xuất các sự kiện lịch hẹn theo đúng múi giờ của cuộc họp.
 */
class GeminiMeetingAnalyzer : MeetingAiAnalyzer {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
                responseSchema = buildResponseSchema()
            }
        )
    }

    private val flashcardModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.3f
                responseMimeType = "application/json"
                responseSchema = buildFlashcardResponseSchema()
            }
        )
    }

    override suspend fun analyze(
        segments: List<RawTranscriptSegment>,
        meetingStartedAt: Instant,
        fallbackTitle: String
    ): Result<MeetingAiAnalysis> = suspendRunCatching {
        if (segments.isEmpty()) {
            error("Không nhận diện được lời nói nào trong bản ghi âm")
        }

        val zone = ZoneId.systemDefault()
        val prompt = buildPrompt(segments, meetingStartedAt, zone)

        val rawResponse = withContext(Dispatchers.IO) {
            model.generateContent(prompt).text.orEmpty()
        }
        val cleanedJson = stripMarkdownFences(rawResponse)
        if (cleanedJson.isBlank()) {
            error("AI không trả về dữ liệu phân tích")
        }

        val payload = json.decodeFromString<AiMeetingPayload>(cleanedJson)
        payload.toDomain(
            fallbackSegments = segments,
            fallbackTitle = fallbackTitle,
            zone = zone
        )
    }

    override suspend fun generateFlashcards(detail: MeetingDetail): Result<List<GeneratedFlashcard>> =
        suspendRunCatching {
            val hasContent = detail.meeting.summary.isNotBlank() ||
                detail.transcript.isNotEmpty() ||
                detail.actionItems.isNotEmpty()
            if (!hasContent) {
                error("Cuộc họp chưa có nội dung tóm tắt hoặc transcript để tạo thẻ ghi nhớ")
            }

            val prompt = buildFlashcardsPrompt(detail)
            val rawResponse = withContext(Dispatchers.IO) {
                flashcardModel.generateContent(prompt).text.orEmpty()
            }
            val cleanedJson = stripMarkdownFences(rawResponse)
            if (cleanedJson.isBlank()) {
                error("AI không trả về dữ liệu thẻ ghi nhớ")
            }

            val payload = json.decodeFromString<AiFlashcardsPayload>(cleanedJson)
            val cards = payload.cards
                .mapNotNull { item ->
                    val front = item.front.trim()
                    val back = item.back.trim()
                    if (front.isEmpty() || back.isEmpty()) null
                    else GeneratedFlashcard(front = front, back = back)
                }
                .distinctBy { it.front.lowercase(Locale.getDefault()) }
                .take(MAX_GENERATED_FLASHCARDS)

            if (cards.isEmpty()) {
                error("AI không tạo được thẻ ghi nhớ nào từ cuộc họp này")
            }
            cards
        }

    private fun buildPrompt(
        segments: List<RawTranscriptSegment>,
        meetingStartedAt: Instant,
        zone: ZoneId
    ): String {
        val localStart = ZonedDateTime.ofInstant(meetingStartedAt, zone)
        val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy HH:mm", Locale.forLanguageTag("vi-VN"))
        val formattedTime = localStart.format(weekdayFormatter)
        val offset = localStart.offset.id

        val transcriptText = segments.joinToString(separator = "\n") { seg ->
            "[${formatClock(seg.startSeconds)}] ${seg.text.trim()}"
        }

        return """
            Bạn là trợ lý thư ký cuộc họp AI tiếng Việt của ứng dụng MeetMind.
            Dưới đây là transcript thô được nhận diện offline bởi mô hình ASR (nên có thể thiếu dấu câu,
            thiếu chữ hoa, hoặc sai chính tả các thuật ngữ tiếng Anh chuyên ngành).

            Thời điểm bắt đầu cuộc họp: $formattedTime (múi giờ $zone, offset $offset, ISO: ${localStart.toOffsetDateTime()}).
            Hãy dùng mốc thời gian này để quy đổi chính xác các cụm từ tương đối như "chiều mai", "thứ Sáu tuần này", "tuần sau", "cuối tháng"...

            Yêu cầu đầu ra JSON đúng schema:
            1. `title`: Tiêu đề ngắn gọn, rõ ý (4–10 từ tiếng Việt).
            2. `summary`: Đoạn tóm tắt mạch lạc, súc tích những ý chính và kết luận của cuộc họp (3–6 câu).
            3. `tags`: Tối đa 5 thẻ từ khóa ngắn gọn.
            4. `participants`: Danh sách chữ viết tắt (2–3 ký tự) hoặc tên người được nhắc tới tham gia cuộc họp.
            5. `transcriptLines`: Chuẩn hóa lại từng câu theo mốc thời gian `startSeconds` (sửa dấu câu, viết hoa, thuật ngữ tiếng Anh bị nghe nhầm). Nếu không rõ người nói, đặt `speaker` là "Người nói 1".
            6. `actionItems`: Các đầu việc cụ thể cần thực hiện sau cuộc họp; `dueDate` định dạng `yyyy-MM-dd` (hoặc rỗng nếu không đề cập).
            7. `suggestedEvents`: Các lịch họp, hẹn gặp, buổi review hoặc deadline được đề cập rõ để thêm vào Google Calendar.
               - `startsAtIso` và `endsAtIso` phải ở chuẩn ISO-8601 có kèm offset múi giờ (ví dụ `2026-12-23T14:00:00+07:00`).
               - Nếu không nêu rõ giờ kết thúc, mặc định dài 60 phút (hoặc sự kiện deadline 30 phút).
               - Nếu cuộc họp không nhắc tới lịch hẹn nào cụ thể, trả về mảng rỗng `[]`.

            Transcript thô:
            $transcriptText
        """.trimIndent()
    }

    private fun buildFlashcardsPrompt(detail: MeetingDetail): String {
        val sb = StringBuilder()
        sb.appendLine("Bạn là trợ lý học tập và ghi nhớ thông minh của ứng dụng MeetMind.")
        sb.appendLine("Dựa trên nội dung cuộc họp / bài giảng dưới đây, hãy tạo từ 5 đến 10 thẻ Flashcard hỏi–đáp ngắn gọn, súc tích bằng tiếng Việt để người dùng ôn tập kiến thức cốt lõi.")
        sb.appendLine("Yêu cầu:")
        sb.appendLine("- Mỗi thẻ gồm `front` (câu hỏi hoặc khái niệm ngắn gọn) và `back` (câu trả lời chính xác, dễ nhớ trong 1–3 câu).")
        sb.appendLine("- Ưu tiên các quyết định quan trọng, khái niệm chính, số liệu, mốc thời gian và đầu việc trọng tâm.")
        sb.appendLine("- Không lặp lại câu hỏi giống nhau.")
        sb.appendLine()
        sb.appendLine("Tiêu đề: ${detail.meeting.title.ifBlank { "Cuộc họp" }}")
        if (detail.meeting.summary.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("Tóm tắt:")
            sb.appendLine(detail.meeting.summary)
        }
        if (detail.actionItems.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Việc cần làm:")
            detail.actionItems.take(15).forEach { item ->
                sb.appendLine("- ${item.content} (Phụ trách: ${item.assignee})")
            }
        }
        if (detail.transcript.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Trích đoạn transcript:")
            val excerpt = detail.transcript
                .take(MAX_TRANSCRIPT_LINES_FOR_FLASHCARDS)
                .joinToString("\n") { line ->
                    "[${formatClock(line.startSeconds)}] ${line.speaker}: ${line.text.trim()}"
                }
                .take(MAX_TRANSCRIPT_CHARS_FOR_FLASHCARDS)
            sb.appendLine(excerpt)
        }
        return sb.toString().trimIndent()
    }

    private fun buildFlashcardResponseSchema(): Schema = Schema.obj(
        properties = mapOf(
            "cards" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string("Câu hỏi hoặc khái niệm ở mặt trước thẻ"),
                        "back" to Schema.string("Câu trả lời ngắn gọn ở mặt sau thẻ")
                    )
                )
            )
        )
    )

    private fun buildResponseSchema(): Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Tiêu đề ngắn gọn của cuộc họp"),
            "summary" to Schema.string("Bản tóm tắt ý chính của cuộc họp"),
            "tags" to Schema.array(Schema.string("Thẻ phân loại ngắn gọn")),
            "participants" to Schema.array(Schema.string("Tên hoặc chữ viết tắt người tham gia")),
            "transcriptLines" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "speaker" to Schema.string("Tên người nói, mặc định Người nói 1"),
                        "startSeconds" to Schema.integer("Mốc thời gian bắt đầu tính bằng giây"),
                        "text" to Schema.string("Câu thoại đã được chuẩn hóa dấu câu và thuật ngữ")
                    )
                )
            ),
            "actionItems" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "content" to Schema.string("Nội dung công việc cần làm"),
                        "assignee" to Schema.string("Người phụ trách, hoặc Chưa giao"),
                        "dueDate" to Schema.string("Ngày hạn yyyy-MM-dd hoặc chuỗi rỗng", nullable = true)
                    )
                )
            ),
            "suggestedEvents" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string("Tên sự kiện lịch"),
                        "description" to Schema.string("Mô tả ngắn cho sự kiện"),
                        "startsAtIso" to Schema.string("Thời điểm bắt đầu chuẩn ISO-8601 có offset"),
                        "endsAtIso" to Schema.string("Thời điểm kết thúc chuẩn ISO-8601 có offset")
                    )
                )
            )
        )
    )

    private fun AiMeetingPayload.toDomain(
        fallbackSegments: List<RawTranscriptSegment>,
        fallbackTitle: String,
        zone: ZoneId
    ): MeetingAiAnalysis {
        val cleanedLines = transcriptLines
            .mapNotNull { line ->
                val text = line.text.trim()
                if (text.isEmpty()) return@mapNotNull null
                AnalyzedTranscriptLine(
                    speaker = line.speaker.trim().ifBlank { DEFAULT_SPEAKER },
                    startSeconds = line.startSeconds.coerceAtLeast(0),
                    text = text
                )
            }
            .ifEmpty {
                fallbackSegments.map { seg ->
                    AnalyzedTranscriptLine(
                        speaker = DEFAULT_SPEAKER,
                        startSeconds = seg.startSeconds.coerceAtLeast(0),
                        text = seg.text.trim()
                    )
                }
            }

        val cleanedActions = actionItems.mapNotNull { item ->
            val content = item.content.trim()
            if (content.isEmpty()) return@mapNotNull null
            AnalyzedActionItem(
                content = content,
                assignee = item.assignee.trim().ifBlank { DEFAULT_ASSIGNEE },
                dueDate = item.dueDate?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching { LocalDate.parse(raw) }.getOrNull()
                }
            )
        }

        val cleanedEvents = suggestedEvents.mapNotNull { event ->
            val eventTitle = event.title.trim()
            val startsAt = parseIsoInstant(event.startsAtIso, zone) ?: return@mapNotNull null
            if (eventTitle.isEmpty()) return@mapNotNull null
            val parsedEnd = parseIsoInstant(event.endsAtIso, zone)
            val endsAt = if (parsedEnd != null && parsedEnd.isAfter(startsAt)) {
                parsedEnd
            } else {
                startsAt.plusSeconds(DEFAULT_EVENT_DURATION_SECONDS)
            }
            AnalyzedCalendarEvent(
                title = eventTitle,
                description = event.description.trim(),
                startsAt = startsAt,
                endsAt = endsAt
            )
        }

        return MeetingAiAnalysis(
            title = title.trim().ifBlank { fallbackTitle },
            summary = summary.trim(),
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5),
            participants = participants.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            transcriptLines = cleanedLines,
            actionItems = cleanedActions,
            suggestedEvents = cleanedEvents
        )
    }

    private fun parseIsoInstant(raw: String, zone: ZoneId): Instant? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(text) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text).atZone(zone).toInstant() }.getOrNull()
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun formatClock(totalSeconds: Int): String =
        "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)

    @Serializable
    private data class AiMeetingPayload(
        val title: String = "",
        val summary: String = "",
        val tags: List<String> = emptyList(),
        val participants: List<String> = emptyList(),
        val transcriptLines: List<AiTranscriptLinePayload> = emptyList(),
        val actionItems: List<AiActionItemPayload> = emptyList(),
        val suggestedEvents: List<AiCalendarEventPayload> = emptyList()
    )

    @Serializable
    private data class AiTranscriptLinePayload(
        val speaker: String = DEFAULT_SPEAKER,
        val startSeconds: Int = 0,
        val text: String = ""
    )

    @Serializable
    private data class AiActionItemPayload(
        val content: String = "",
        val assignee: String = DEFAULT_ASSIGNEE,
        val dueDate: String? = null
    )

    @Serializable
    private data class AiCalendarEventPayload(
        val title: String = "",
        val description: String = "",
        val startsAtIso: String = "",
        val endsAtIso: String = ""
    )

    @Serializable
    private data class AiFlashcardsPayload(
        val cards: List<AiFlashcardItemPayload> = emptyList()
    )

    @Serializable
    private data class AiFlashcardItemPayload(
        val front: String = "",
        val back: String = ""
    )

    private companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"
        const val DEFAULT_SPEAKER = "Người nói 1"
        const val DEFAULT_ASSIGNEE = "Chưa giao"
        const val DEFAULT_EVENT_DURATION_SECONDS = 3600L
        const val MAX_GENERATED_FLASHCARDS = 12
        const val MAX_TRANSCRIPT_LINES_FOR_FLASHCARDS = 60
        const val MAX_TRANSCRIPT_CHARS_FOR_FLASHCARDS = 6_000
    }
}
