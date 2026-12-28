package com.team7.meetmind.domain.usecase.flashcard

import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow

class ObserveDecksUseCase(
    private val flashcardRepository: FlashcardRepository
) {
    fun observeDecks(): Flow<List<Deck>> = flashcardRepository.observeDecks()
    fun observeCards(deckId: Long): Flow<List<Flashcard>> = flashcardRepository.observeCards(deckId)
    suspend fun getDeck(deckId: Long): Deck? = flashcardRepository.getDeck(deckId)
    suspend fun deleteDeck(deckId: Long) = flashcardRepository.deleteDeck(deckId)
}
