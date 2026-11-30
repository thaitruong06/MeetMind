package com.team7.meetmind.domain.repository

import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import kotlinx.coroutines.flow.Flow

interface FlashcardRepository {
    fun observeDecks(): Flow<List<Deck>>
    suspend fun getDeck(id: Long): Deck?
    suspend fun saveDeck(deck: Deck): Long
    suspend fun deleteDeck(id: Long)
    fun observeCards(deckId: Long): Flow<List<Flashcard>>
    suspend fun getCard(id: Long): Flashcard?
    suspend fun saveCard(card: Flashcard): Long
    suspend fun deleteCard(id: Long)
    suspend fun deleteCards(deckId: Long)
}
