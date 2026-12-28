package com.team7.meetmind.domain.usecase.flashcard

import com.team7.meetmind.domain.model.Flashcard
import kotlin.math.roundToInt

enum class ReviewQuality(
    val score: Int,
    val label: String
) {
    AGAIN(score = 1, label = "Lại"),
    HARD(score = 3, label = "Khó"),
    GOOD(score = 4, label = "Nhớ"),
    EASY(score = 5, label = "Dễ")
}

object Sm2Scheduler {
    const val MILLIS_PER_DAY = 86_400_000L
    private const val MIN_EASE_FACTOR = 1.3f

    fun calculateNext(
        card: Flashcard,
        quality: ReviewQuality,
        nowMillis: Long = System.currentTimeMillis()
    ): Flashcard {
        val q = quality.score
        val delta = 0.1f - (5 - q) * (0.08f + (5 - q) * 0.02f)
        val nextEase = (card.easeFactor + delta).coerceAtLeast(MIN_EASE_FACTOR)

        val (nextRepetitions, nextIntervalDays) = when (quality) {
            ReviewQuality.AGAIN -> 0 to 1
            ReviewQuality.HARD -> {
                val reps = card.repetitions + 1
                val days = when (reps) {
                    1 -> 1
                    2 -> 3
                    else -> (card.intervalDays * 1.2f).roundToInt().coerceAtLeast(1)
                }
                reps to days
            }
            ReviewQuality.GOOD -> {
                val reps = card.repetitions + 1
                val days = when (reps) {
                    1 -> 1
                    2 -> 6
                    else -> (card.intervalDays * nextEase).roundToInt().coerceAtLeast(1)
                }
                reps to days
            }
            ReviewQuality.EASY -> {
                val reps = card.repetitions + 1
                val days = when (reps) {
                    1 -> 4
                    2 -> 10
                    else -> (card.intervalDays * nextEase * 1.3f).roundToInt().coerceAtLeast(1)
                }
                reps to days
            }
        }

        val nextReviewDate = if (quality == ReviewQuality.AGAIN) {
            nowMillis
        } else {
            nowMillis + nextIntervalDays * MILLIS_PER_DAY
        }

        return card.copy(
            repetitions = nextRepetitions,
            intervalDays = nextIntervalDays,
            easeFactor = nextEase,
            nextReviewDate = nextReviewDate
        )
    }
}
