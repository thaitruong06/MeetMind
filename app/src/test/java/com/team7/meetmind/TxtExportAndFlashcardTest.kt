package com.team7.meetmind

import com.team7.meetmind.data.export.DocxMeetingGenerator
import com.team7.meetmind.data.export.TxtMeetingFormatter
import com.team7.meetmind.domain.model.ActionItem
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.model.GeneratedFlashcard
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingAiAnalysis
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.model.RawTranscriptSegment
import com.team7.meetmind.domain.model.TranscriptLine
import com.team7.meetmind.domain.repository.FlashcardRepository
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer
import com.team7.meetmind.domain.usecase.flashcard.GenerateMeetingFlashcardsUseCase
import com.team7.meetmind.domain.usecase.flashcard.ReviewFlashcardUseCase
import com.team7.meetmind.domain.usecase.flashcard.ReviewQuality
import com.team7.meetmind.domain.usecase.flashcard.Sm2Scheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipFile
import kotlin.math.roundToInt

class TxtExportAndFlashcardTest {

    private val baseCard = Flashcard(
        id = 1L,
        deckId = 10L,
        front = "Khái niệm SM-2 là gì?",
        back = "Thuật toán lặp lại ngắt quãng tối ưu lịch ôn tập.",
        sourceInfo = "Bài giảng AI",
        repetitions = 0,
        intervalDays = 1,
        easeFactor = 2.5f,
        nextReviewDate = 0L
    )

    private val sampleDetail = MeetingDetail(
        meeting = Meeting(
            id = "m1",
            title = "Họp tổng kết Quý 4 <Draft> & Kế hoạch \"2027\"",
            summary = "Đội thống nhất mục tiêu phát hành phiên bản mới & tối ưu độ trễ.",
            startedAt = Instant.parse("2026-12-29T08:30:00Z"),
            durationSeconds = 125,
            folderId = "f1",
            folderName = "Dự án",
            folderColorHex = null,
            tags = listOf("Q4", "roadmap"),
            participants = listOf("AN", "BM"),
            pendingActionItems = 1
        ),
        transcript = listOf(
            TranscriptLine(id = "t1", speaker = "An", startSeconds = 5, text = "Bắt đầu đánh giá tiến độ."),
            TranscriptLine(id = "t2", speaker = "Bình", startSeconds = 75, text = "Đã hoàn tất module PDF và DOCX.")
        ),
        actionItems = listOf(
            ActionItem(
                id = "a1",
                content = "Cập nhật tài liệu kiểm thử",
                assignee = "An",
                dueDate = LocalDate.of(2026, 12, 31),
                done = false
            ),
            ActionItem(
                id = "a2",
                content = "Chốt bản dịch tiếng Việt",
                assignee = "Bình",
                dueDate = null,
                done = true
            )
        ),
        suggestedEvents = listOf(
            CalendarEvent(
                id = "e1",
                title = "Demo bảo vệ đồ án",
                startsAt = Instant.parse("2027-01-05T02:00:00Z"),
                endsAt = Instant.parse("2027-01-05T03:00:00Z"),
                autoRecord = false,
                description = "Phòng B1-204"
            )
        )
    )

    @Test
    fun sm2GoodProgressesIntervalsAndReviewDates() {
        val now = 1_700_000_000_000L

        val first = Sm2Scheduler.calculateNext(baseCard, ReviewQuality.GOOD, now)
        assertEquals(1, first.repetitions)
        assertEquals(1, first.intervalDays)
        assertEquals(now + 1 * Sm2Scheduler.MILLIS_PER_DAY, first.nextReviewDate)

        val second = Sm2Scheduler.calculateNext(first, ReviewQuality.GOOD, now)
        assertEquals(2, second.repetitions)
        assertEquals(6, second.intervalDays)
        assertEquals(now + 6 * Sm2Scheduler.MILLIS_PER_DAY, second.nextReviewDate)

        val third = Sm2Scheduler.calculateNext(second, ReviewQuality.GOOD, now)
        assertEquals(3, third.repetitions)
        val expectedDays = (6 * third.easeFactor).roundToInt().coerceAtLeast(1)
        assertEquals(expectedDays, third.intervalDays)
        assertEquals(now + expectedDays * Sm2Scheduler.MILLIS_PER_DAY, third.nextReviewDate)
    }

    @Test
    fun sm2EasyIncreasesEaseAndUsesLongerIntervals() {
        val now = 1_700_000_000_000L

        val first = Sm2Scheduler.calculateNext(baseCard, ReviewQuality.EASY, now)
        assertEquals(1, first.repetitions)
        assertEquals(4, first.intervalDays)
        assertTrue(first.easeFactor > baseCard.easeFactor)

        val second = Sm2Scheduler.calculateNext(first, ReviewQuality.EASY, now)
        assertEquals(2, second.repetitions)
        assertEquals(10, second.intervalDays)
        assertEquals(now + 10 * Sm2Scheduler.MILLIS_PER_DAY, second.nextReviewDate)
    }

    @Test
    fun sm2HardUsesConservativeIntervalsAndClampsEase() {
        val now = 1_700_000_000_000L

        val first = Sm2Scheduler.calculateNext(baseCard, ReviewQuality.HARD, now)
        assertEquals(1, first.repetitions)
        assertEquals(1, first.intervalDays)
        assertTrue(first.easeFactor >= 1.3f)

        val second = Sm2Scheduler.calculateNext(first, ReviewQuality.HARD, now)
        assertEquals(2, second.repetitions)
        assertEquals(3, second.intervalDays)
        assertTrue(second.easeFactor >= 1.3f)
    }

    @Test
    fun sm2AgainResetsRepetitionsAndClampsEaseFactor() {
        val now = 1_700_000_000_000L
        var card = baseCard.copy(repetitions = 4, intervalDays = 20, easeFactor = 2.0f)

        repeat(10) {
            card = Sm2Scheduler.calculateNext(card, ReviewQuality.AGAIN, now)
        }

        assertEquals(0, card.repetitions)
        assertEquals(1, card.intervalDays)
        assertEquals(now, card.nextReviewDate)
        assertEquals(1.3f, card.easeFactor, 0.0001f)
    }

    @Test
    fun flashcardUseCasesPersistDeckCardsAndReviews() = runBlocking {
        val fakeRepo = FakeFlashcardRepository()
        val fakeAnalyzer = FakeFlashcardAiAnalyzer(
            Result.success(
                listOf(
                    GeneratedFlashcard(front = "Q1?", back = "A1"),
                    GeneratedFlashcard(front = "Q2?", back = "A2")
                )
            )
        )
        val generateUseCase = GenerateMeetingFlashcardsUseCase(fakeAnalyzer, fakeRepo)
        val reviewUseCase = ReviewFlashcardUseCase(fakeRepo)

        val deckResult = generateUseCase(sampleDetail)
        assertTrue(deckResult.isSuccess)
        val deckId = deckResult.getOrThrow()
        assertEquals(1, fakeRepo.savedDecks.size)
        assertEquals(2, fakeRepo.savedCards.size)
        assertEquals(deckId, fakeRepo.savedCards.first().deckId)

        val reviewNow = 1_700_000_000_000L
        val firstCard = fakeRepo.savedCards.first()
        val reviewed = reviewUseCase(firstCard, ReviewQuality.GOOD, reviewNow)
        assertTrue(reviewed.isSuccess)
        val updatedCard = fakeRepo.getCard(firstCard.id)!!
        assertEquals(1, updatedCard.repetitions)
        assertEquals(reviewNow + Sm2Scheduler.MILLIS_PER_DAY, updatedCard.nextReviewDate)

        // When AI fails, no new deck or cards are saved
        val failingGenerate = GenerateMeetingFlashcardsUseCase(
            FakeFlashcardAiAnalyzer(Result.failure(IllegalStateException("AI lỗi"))),
            fakeRepo
        )
        assertTrue(failingGenerate(sampleDetail).isFailure)
        assertEquals(1, fakeRepo.savedDecks.size)
        assertEquals(2, fakeRepo.savedCards.size)
    }

    @Test
    fun txtFormatterRendersFullMinutesAndShareSummary() {
        val fullText = TxtMeetingFormatter.formatFullMinutes(sampleDetail, ZoneOffset.UTC)
        assertTrue(fullText.contains("BIÊN BẢN CUỘC HỌP — MEETMIND"))
        assertTrue(fullText.contains("Họp tổng kết Quý 4 <Draft> & Kế hoạch \"2027\""))
        assertTrue(fullText.contains("29/12/2026 08:30"))
        assertTrue(fullText.contains("2 phút 5 giây"))
        assertTrue(fullText.contains("Thư mục: Dự án"))
        assertTrue(fullText.contains("Người tham gia: AN, BM"))
        assertTrue(fullText.contains("#Q4, #roadmap"))
        assertTrue(fullText.contains("1. [ ] Cập nhật tài liệu kiểm thử (Phụ trách: An · Hạn: 31/12/2026)"))
        assertTrue(fullText.contains("2. [x] Chốt bản dịch tiếng Việt (Phụ trách: Bình · Hạn: không có hạn)"))
        assertTrue(fullText.contains("Demo bảo vệ đồ án (05/01/2027 02:00 - 03:00)"))
        assertTrue(fullText.contains("[00:05] An: Bắt đầu đánh giá tiến độ."))
        assertTrue(fullText.contains("[01:15] Bình: Đã hoàn tất module PDF và DOCX."))

        val emptyDetail = MeetingDetail(
            meeting = Meeting(
                id = "m-empty",
                title = "",
                summary = "",
                startedAt = Instant.parse("2026-12-29T00:00:00Z"),
                durationSeconds = 0,
                folderId = null,
                folderName = null,
                folderColorHex = null,
                tags = emptyList(),
                participants = emptyList(),
                pendingActionItems = 0
            ),
            transcript = emptyList(),
            actionItems = emptyList(),
            suggestedEvents = emptyList()
        )
        val emptyText = TxtMeetingFormatter.formatFullMinutes(emptyDetail, ZoneOffset.UTC)
        assertTrue(emptyText.contains("Cuộc họp chưa đặt tên"))
        assertTrue(emptyText.contains("0 giây"))
        assertTrue(emptyText.contains("Chưa phân loại"))
        assertTrue(emptyText.contains("Chưa có tóm tắt cho cuộc họp này."))
        assertTrue(emptyText.contains("Không có việc cần làm."))
        assertTrue(emptyText.contains("Không có lịch hẹn đề xuất."))
        assertTrue(emptyText.contains("Chưa có transcript."))

        val shareText = TxtMeetingFormatter.formatShareSummary(sampleDetail, ZoneOffset.UTC)
        assertTrue(shareText.contains(sampleDetail.meeting.title))
        assertTrue(shareText.contains(sampleDetail.meeting.summary))
        assertTrue(shareText.contains("- [ ] Cập nhật tài liệu kiểm thử (An · 31/12/2026)"))
        assertTrue(shareText.contains("Demo bảo vệ đồ án"))
        assertTrue(shareText.contains("— Trích xuất từ MeetMind"))
        assertFalse(shareText.contains("[00:05] An:"))
    }

    @Test
    fun docxGeneratorWritesValidOpenXmlStructureAndEscapesSpecialChars() {
        val tempFile = File.createTempFile("meetmind-test-", ".docx")
        try {
            DocxMeetingGenerator.generate(sampleDetail, tempFile, ZoneOffset.UTC)
            assertTrue(tempFile.length() > 0L)

            ZipFile(tempFile).use { zip ->
                val expectedEntries = listOf(
                    "[Content_Types].xml",
                    "_rels/.rels",
                    "word/_rels/document.xml.rels",
                    "word/styles.xml",
                    "word/document.xml"
                )
                expectedEntries.forEach { name ->
                    assertTrue("Missing entry $name", zip.getEntry(name) != null)
                }

                val documentXml = zip.getInputStream(zip.getEntry("word/document.xml"))
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                assertTrue(documentXml.contains("&lt;Draft&gt;"))
                assertTrue(documentXml.contains("&amp;"))
                assertTrue(documentXml.contains("&quot;2027&quot;"))
                assertFalse(documentXml.contains("<Draft>"))
                assertTrue(documentXml.contains("Cập nhật tài liệu kiểm thử"))
                assertTrue(documentXml.contains("[01:15] Bình: "))
            }
        } finally {
            tempFile.delete()
        }
    }

    private class FakeFlashcardRepository : FlashcardRepository {
        private var nextDeckId = 1L
        private var nextCardId = 1L
        val savedDecks = mutableListOf<Deck>()
        val savedCards = mutableListOf<Flashcard>()
        private val decksFlow = MutableStateFlow<List<Deck>>(emptyList())
        private val cardsFlow = MutableStateFlow<List<Flashcard>>(emptyList())

        override fun observeDecks(): Flow<List<Deck>> = decksFlow
        override suspend fun getDeck(id: Long): Deck? = savedDecks.firstOrNull { it.id == id }
        override suspend fun saveDeck(deck: Deck): Long {
            val saved = if (deck.id == 0L) deck.copy(id = nextDeckId++) else deck
            savedDecks.removeAll { it.id == saved.id }
            savedDecks += saved
            decksFlow.value = savedDecks.toList()
            return saved.id
        }
        override suspend fun deleteDeck(id: Long) {
            savedDecks.removeAll { it.id == id }
            savedCards.removeAll { it.deckId == id }
            decksFlow.value = savedDecks.toList()
            cardsFlow.value = savedCards.toList()
        }
        override fun observeCards(deckId: Long): Flow<List<Flashcard>> =
            cardsFlow.map { list -> list.filter { it.deckId == deckId } }
        override suspend fun getCard(id: Long): Flashcard? = savedCards.firstOrNull { it.id == id }
        override suspend fun saveCard(card: Flashcard): Long {
            val saved = if (card.id == 0L) card.copy(id = nextCardId++) else card
            savedCards.removeAll { it.id == saved.id }
            savedCards += saved
            cardsFlow.value = savedCards.toList()
            return saved.id
        }
        override suspend fun deleteCard(id: Long) {
            savedCards.removeAll { it.id == id }
            cardsFlow.value = savedCards.toList()
        }
        override suspend fun deleteCards(deckId: Long) {
            savedCards.removeAll { it.deckId == deckId }
            cardsFlow.value = savedCards.toList()
        }
    }

    private class FakeFlashcardAiAnalyzer(
        private val flashcardsResult: Result<List<GeneratedFlashcard>>
    ) : MeetingAiAnalyzer {
        override suspend fun analyze(
            segments: List<RawTranscriptSegment>,
            meetingStartedAt: Instant,
            fallbackTitle: String
        ): Result<MeetingAiAnalysis> = error("Not used")

        override suspend fun generateFlashcards(detail: MeetingDetail): Result<List<GeneratedFlashcard>> =
            flashcardsResult
    }
}
