package com.team7.meetmind.domain.usecase.flashcard

import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.repository.FlashcardRepository
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer

class GenerateMeetingFlashcardsUseCase(
    private val meetingAiAnalyzer: MeetingAiAnalyzer,
    private val flashcardRepository: FlashcardRepository
) {
    suspend operator fun invoke(detail: MeetingDetail): Result<Long> {
        val generated = meetingAiAnalyzer.generateFlashcards(detail)
            .getOrElse { return Result.failure(it) }

        return suspendRunCatching {
            val now = System.currentTimeMillis()
            val deckTitle = detail.meeting.title.trim().ifBlank { "Thẻ ghi nhớ cuộc họp" }
            val deckId = flashcardRepository.saveDeck(
                Deck(
                    title = deckTitle,
                    description = "${generated.size} thẻ tạo bởi AI",
                    createdAt = now
                )
            )
            generated.forEach { card ->
                flashcardRepository.saveCard(
                    Flashcard(
                        deckId = deckId,
                        front = card.front,
                        back = card.back,
                        sourceInfo = deckTitle,
                        nextReviewDate = now
                    )
                )
            }
            deckId
        }
    }
}
