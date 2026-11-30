package com.team7.meetmind.domain.model

data class Deck(val id: Long = 0, val title: String, val description: String, val createdAt: Long)

data class Flashcard(
    val id: Long = 0,
    val deckId: Long,
    val front: String,
    val back: String,
    val sourceInfo: String = "",
    val repetitions: Int = 0,
    val intervalDays: Int = 1,
    val easeFactor: Float = 2.5f,
    val nextReviewDate: Long
)
