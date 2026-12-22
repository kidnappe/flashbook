package com.flashcard.app.core.review

import com.flashcard.app.core.fsrs.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReviewSchedulerTest {
    private val now = 1_700_000_000_000L
    private val dayMs = ReviewScheduler.DAY_MS

    @Test
    fun newCard_good_graduatesToReviewInTwoDays() {
        val result = ReviewScheduler.schedule(
            current = CardState("c1"),
            rating = Rating.GOOD,
            now = now,
            fuzz = false
        )
        assertEquals(ReviewState.REVIEW, result.state.state)
        assertEquals(2, result.intervalDays)
        assertEquals(now + 2 * dayMs, result.state.due)
        assertEquals(1, result.state.reps)
        assertEquals(0, result.state.lapses)
        assertFalse(result.requeueSoon)
    }

    @Test
    fun newCard_again_entersLearningForTenMinutes() {
        val result = ReviewScheduler.schedule(
            current = CardState("c1"),
            rating = Rating.AGAIN,
            now = now,
            fuzz = false
        )
        assertEquals(ReviewState.LEARNING, result.state.state)
        assertEquals(0, result.intervalDays)
        assertEquals(now + ReviewScheduler.AGAIN_STEP_MS, result.state.due)
        assertEquals(1, result.state.reps)
        assertEquals(0, result.state.lapses)
        assertTrue(result.requeueSoon)
    }

    @Test
    fun learningCard_good_graduatesToReview() {
        val learning = CardState(
            cardId = "c1",
            state = ReviewState.LEARNING,
            stability = 0.212,
            difficulty = 6.4133,
            due = now,
            lastReview = now - ReviewScheduler.AGAIN_STEP_MS,
            reps = 1
        )
        val result = ReviewScheduler.schedule(learning, Rating.GOOD, now, fuzz = false)
        assertEquals(ReviewState.REVIEW, result.state.state)
        assertEquals(1, result.intervalDays)
        assertEquals(now + dayMs, result.state.due)
        assertTrue(result.state.stability > learning.stability)
        assertEquals(2, result.state.reps)
    }

    @Test
    fun reviewCard_again_entersRelearningAndCountsLapse() {
        val review = CardState(
            cardId = "c1",
            state = ReviewState.REVIEW,
            stability = 10.0,
            difficulty = 5.0,
            due = now,
            lastReview = now - 10 * dayMs,
            reps = 3,
            lapses = 1
        )
        val result = ReviewScheduler.schedule(review, Rating.AGAIN, now, fuzz = false)
        assertEquals(ReviewState.RELEARNING, result.state.state)
        assertEquals(now + ReviewScheduler.AGAIN_STEP_MS, result.state.due)
        assertEquals(2, result.state.lapses)
        assertEquals(4, result.state.reps)
        assertTrue(result.state.stability < review.stability)
    }

    @Test
    fun reviewCard_good_increasesInterval() {
        val review = CardState(
            cardId = "c1",
            state = ReviewState.REVIEW,
            stability = 10.0,
            difficulty = 5.0,
            due = now,
            lastReview = now - 10 * dayMs,
            reps = 2
        )
        val result = ReviewScheduler.schedule(review, Rating.GOOD, now, fuzz = false)
        assertEquals(ReviewState.REVIEW, result.state.state)
        assertTrue(result.intervalDays > 10)
        assertEquals(now + result.intervalDays * dayMs, result.state.due)
    }

    @Test
    fun fuzz_keepsIntervalInReasonableRange() {
        val review = CardState(
            cardId = "c1",
            state = ReviewState.REVIEW,
            stability = 20.0,
            difficulty = 5.0,
            due = now,
            lastReview = now - 20 * dayMs,
            reps = 1
        )
        val base = ReviewScheduler.schedule(review, Rating.GOOD, now, fuzz = false).intervalDays
        repeat(20) { seed ->
            val fuzzed = ReviewScheduler.schedule(
                review,
                Rating.GOOD,
                now,
                fuzz = true,
                random = Random(seed)
            ).intervalDays
            assertTrue(fuzzed in 1..(base * 1.2).toInt())
        }
    }

    @Test
    fun elapsedDays_usesCalendarDays() {
        assertEquals(0, ReviewScheduler.elapsedDays(now, now + 60_000L))
        assertEquals(1, ReviewScheduler.elapsedDays(now, now + dayMs))
    }
}
