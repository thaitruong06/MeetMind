package com.team7.meetmind.domain.usecase.flashcard

import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.repository.FlashcardRepository

class ReviewFlashcardUseCase(
    private val flashcardRepository: FlashcardRepository
) {
    suspend operator fun invoke(
        card: Flashcard,
        quality: ReviewQuality,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Flashcard> = suspendRunCatching {
        val updated = Sm2Scheduler.calculateNext(
            card = card,
            quality = quality,
            nowMillis = nowMillis
        )
        flashcardRepository.saveCard(updated)
        updated
    }
}
