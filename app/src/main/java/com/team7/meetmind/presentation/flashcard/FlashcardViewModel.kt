package com.team7.meetmind.presentation.flashcard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.usecase.flashcard.ObserveDecksUseCase
import com.team7.meetmind.domain.usecase.flashcard.ReviewFlashcardUseCase
import com.team7.meetmind.domain.usecase.flashcard.ReviewQuality
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeckSummaryUi(
    val deck: Deck,
    val totalCards: Int,
    val dueCards: Int
)

data class FlashcardUiState(
    val isLoading: Boolean = true,
    val decks: List<DeckSummaryUi> = emptyList(),
    val activeDeck: Deck? = null,
    val sessionQueue: List<Flashcard> = emptyList(),
    val currentIndex: Int = 0,
    val isFlipped: Boolean = false,
    val reviewedCount: Int = 0,
    val sessionCompleted: Boolean = false,
    val transientMessage: String? = null
) {
    val currentCard: Flashcard?
        get() = sessionQueue.getOrNull(currentIndex)
}

@OptIn(ExperimentalCoroutinesApi::class)
class FlashcardViewModel(
    private val initialDeckId: Long,
    private val observeDecksUseCase: ObserveDecksUseCase,
    private val reviewFlashcardUseCase: ReviewFlashcardUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(FlashcardUiState())
    val uiState: StateFlow<FlashcardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeDecksUseCase.observeDecks()
                .flatMapLatest { decks ->
                    if (decks.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        val summaryFlows = decks.map { deck ->
                            observeDecksUseCase.observeCards(deck.id).map { cards ->
                                val now = System.currentTimeMillis()
                                DeckSummaryUi(
                                    deck = deck,
                                    totalCards = cards.size,
                                    dueCards = cards.count { it.nextReviewDate <= now }
                                )
                            }
                        }
                        combine(summaryFlows) { summaries -> summaries.toList() }
                    }
                }
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            transientMessage = error.message ?: "Không tải được danh sách thẻ ghi nhớ"
                        )
                    }
                }
                .collect { summaries ->
                    _uiState.update { it.copy(isLoading = false, decks = summaries) }
                }
        }

        if (initialDeckId > 0L) {
            openDeck(initialDeckId)
        }
    }

    fun openDeck(deckId: Long) {
        viewModelScope.launch {
            val deck = observeDecksUseCase.getDeck(deckId)
            if (deck == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        transientMessage = "Không tìm thấy bộ thẻ ghi nhớ"
                    )
                }
                return@launch
            }
            val cards = observeDecksUseCase.observeCards(deckId).first()
            val now = System.currentTimeMillis()
            val due = cards.filter { it.nextReviewDate <= now }
            val queue = if (due.isNotEmpty()) due else cards
            _uiState.update {
                it.copy(
                    isLoading = false,
                    activeDeck = deck,
                    sessionQueue = queue,
                    currentIndex = 0,
                    isFlipped = false,
                    reviewedCount = 0,
                    sessionCompleted = queue.isEmpty()
                )
            }
        }
    }

    fun flipCard() {
        if (_uiState.value.currentCard == null || _uiState.value.sessionCompleted) return
        _uiState.update { it.copy(isFlipped = !it.isFlipped) }
    }

    fun rateCurrentCard(quality: ReviewQuality) {
        val state = _uiState.value
        val card = state.currentCard ?: return
        viewModelScope.launch {
            val updated = reviewFlashcardUseCase(card, quality).getOrElse { card }
            _uiState.update { current ->
                val nextQueue = if (quality == ReviewQuality.AGAIN) {
                    current.sessionQueue + updated
                } else {
                    current.sessionQueue
                }
                val nextIndex = current.currentIndex + 1
                val completed = nextIndex >= nextQueue.size
                current.copy(
                    sessionQueue = nextQueue,
                    currentIndex = nextIndex,
                    isFlipped = false,
                    reviewedCount = current.reviewedCount + 1,
                    sessionCompleted = completed
                )
            }
        }
    }

    fun restartActiveDeck() {
        val deck = _uiState.value.activeDeck ?: return
        viewModelScope.launch {
            val cards = observeDecksUseCase.observeCards(deck.id).first()
            _uiState.update {
                it.copy(
                    sessionQueue = cards,
                    currentIndex = 0,
                    isFlipped = false,
                    reviewedCount = 0,
                    sessionCompleted = cards.isEmpty()
                )
            }
        }
    }

    fun closeActiveDeck() {
        _uiState.update {
            it.copy(
                activeDeck = null,
                sessionQueue = emptyList(),
                currentIndex = 0,
                isFlipped = false,
                reviewedCount = 0,
                sessionCompleted = false
            )
        }
    }

    fun deleteDeck(deckId: Long) {
        viewModelScope.launch {
            runCatching { observeDecksUseCase.deleteDeck(deckId) }
                .onSuccess {
                    _uiState.update { state ->
                        val closed = if (state.activeDeck?.id == deckId) {
                            state.copy(
                                activeDeck = null,
                                sessionQueue = emptyList(),
                                currentIndex = 0,
                                isFlipped = false,
                                sessionCompleted = false
                            )
                        } else {
                            state
                        }
                        closed.copy(transientMessage = "Đã xóa bộ thẻ ghi nhớ")
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(transientMessage = error.message ?: "Không xóa được bộ thẻ ghi nhớ")
                    }
                }
        }
    }

    fun onTransientMessageShown() {
        _uiState.update { it.copy(transientMessage = null) }
    }
}
