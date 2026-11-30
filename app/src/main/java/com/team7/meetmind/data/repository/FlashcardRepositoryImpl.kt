package com.team7.meetmind.data.repository

import com.team7.meetmind.data.local.flashcard.CardDao
import com.team7.meetmind.data.local.flashcard.CardEntity
import com.team7.meetmind.data.local.flashcard.DeckDao
import com.team7.meetmind.data.local.flashcard.DeckEntity
import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FlashcardRepositoryImpl(private val decks: DeckDao, private val cards: CardDao) : FlashcardRepository {
    override fun observeDecks(): Flow<List<Deck>> = decks.observeAll().map { rows -> rows.map { it.toDomain() } }
    override suspend fun getDeck(id: Long): Deck? = decks.getById(id)?.toDomain()
    override suspend fun saveDeck(deck: Deck): Long = if (deck.id == 0L) decks.insert(deck.toEntity()) else {
        check(decks.update(deck.toEntity()) > 0) { "Deck not found: ${deck.id}" }; deck.id
    }
    override suspend fun deleteDeck(id: Long) { decks.deleteById(id) }
    override fun observeCards(deckId: Long): Flow<List<Flashcard>> = cards.observeByDeck(deckId).map { rows -> rows.map { it.toDomain() } }
    override suspend fun getCard(id: Long): Flashcard? = cards.getById(id)?.toDomain()
    override suspend fun saveCard(card: Flashcard): Long = if (card.id == 0L) cards.insert(card.toEntity()) else {
        check(cards.update(card.toEntity()) > 0) { "Card not found: ${card.id}" }; card.id
    }
    override suspend fun deleteCard(id: Long) { cards.deleteById(id) }
    override suspend fun deleteCards(deckId: Long) { cards.deleteByDeck(deckId) }

    private fun DeckEntity.toDomain() = Deck(id, title, description, createdAt)
    private fun Deck.toEntity() = DeckEntity(id, title, description, createdAt)
    private fun CardEntity.toDomain() = Flashcard(id, deckId, front, back, sourceInfo, repetitions, intervalDays, easeFactor, nextReviewDate)
    private fun Flashcard.toEntity() = CardEntity(id, deckId, front, back, sourceInfo, repetitions, intervalDays, easeFactor, nextReviewDate)
}
