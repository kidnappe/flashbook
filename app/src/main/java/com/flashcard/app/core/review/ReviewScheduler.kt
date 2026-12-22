package com.flashcard.app.core.review

import com.flashcard.app.core.fsrs.FsrsEngine
import com.flashcard.app.core.fsrs.FsrsParams
import com.flashcard.app.core.fsrs.MemoryState
import com.flashcard.app.core.fsrs.Rating
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.random.Random

enum class ReviewState(val value: Int) {
    NEW(0), LEARNING(1), REVIEW(2), RELEARNING(3);

    companion object {
        fun fromValue(value: Int): ReviewState = entries.firstOrNull { it.value == value } ?: NEW
    }
}

data class CardState(
    val cardId: String,
    val state: ReviewState = ReviewState.NEW,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val due: Long = 0L,
    val lastReview: Long = 0L,
    val reps: Int = 0,
    val lapses: Int = 0,
    val step: Int = 0
)

data class ScheduleResult(
    val state: CardState,
    val intervalDays: Int,
    val requeueSoon: Boolean
)

/**
 * 复习调度：FSRS-6 + 混合学习步骤。
 * - Again：进入/保持在 Learning/Relearning，10 分钟后当次会话重现
 * - Hard/Good/Easy：按 FSRS 稳定性换算天级间隔，进入 Review
 */
object ReviewScheduler {
    const val AGAIN_STEP_MS: Long = 10 * 60 * 1000L
    const val DAY_MS: Long = 24 * 60 * 60 * 1000L

    private val fuzzRanges = listOf(
        Triple(2.5, 7.0, 0.15),
        Triple(7.0, 20.0, 0.10),
        Triple(20.0, 120.0, 0.05)
    )

    fun schedule(
        current: CardState,
        rating: Rating,
        now: Long,
        params: FsrsParams = FsrsParams(),
        fuzz: Boolean = true,
        random: Random = Random.Default
    ): ScheduleResult {
        val engine = FsrsEngine(params)
        val memory = if (current.stability == 0.0 && current.difficulty == 0.0) {
            null
        } else {
            MemoryState(current.stability, current.difficulty)
        }
        val elapsedDays = elapsedDays(current.lastReview, now)
        val nextMemory = engine.nextState(memory, elapsedDays, rating)
        val reps = current.reps + 1

        if (rating == Rating.AGAIN) {
            val nextState = when (current.state) {
                ReviewState.NEW, ReviewState.LEARNING -> ReviewState.LEARNING
                ReviewState.REVIEW, ReviewState.RELEARNING -> ReviewState.RELEARNING
            }
            val lapses = current.lapses + if (current.state == ReviewState.REVIEW || current.state == ReviewState.RELEARNING) 1 else 0
            val updated = current.copy(
                state = nextState,
                stability = nextMemory.stability,
                difficulty = nextMemory.difficulty,
                due = now + AGAIN_STEP_MS,
                lastReview = now,
                reps = reps,
                lapses = lapses,
                step = 0
            )
            return ScheduleResult(updated, intervalDays = 0, requeueSoon = true)
        }

        val baseInterval = engine.nextIntervalDays(nextMemory.stability)
        val interval = if (fuzz) fuzzInterval(baseInterval, params.maximumIntervalDays, random) else baseInterval
        val updated = current.copy(
            state = ReviewState.REVIEW,
            stability = nextMemory.stability,
            difficulty = nextMemory.difficulty,
            due = now + interval * DAY_MS,
            lastReview = now,
            reps = reps,
            step = 0
        )
        return ScheduleResult(updated, intervalDays = interval, requeueSoon = false)
    }

    fun elapsedDays(lastReview: Long, now: Long): Int {
        if (lastReview <= 0L || now <= lastReview) return 0
        val zone = ZoneId.systemDefault()
        val from = Instant.ofEpochMilli(lastReview).atZone(zone).toLocalDate()
        val to = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(from, to).toInt().coerceAtLeast(0)
    }

    private fun fuzzInterval(interval: Int, maxInterval: Int, random: Random): Int {
        if (interval < 2) return interval
        val range = fuzzRanges.firstOrNull { interval < it.second } ?: return interval
        val delta = (interval * range.third * random.nextDouble(-1.0, 1.0)).roundToInt()
        return (interval + delta).coerceIn(1, maxInterval)
    }
}
