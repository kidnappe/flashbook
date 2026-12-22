package com.flashcard.app.core.review

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewQueuePlannerTest {
    private val now = 10_000L

    private fun state(
        id: String,
        state: ReviewState,
        due: Long = 0L
    ) = CardState(cardId = id, state = state, due = due)

    @Test
    fun plan_ordersLearningThenReviewThenNew() {
        val states = listOf(
            state("new-1", ReviewState.NEW),
            state("review-due", ReviewState.REVIEW, due = now - 100),
            state("review-future", ReviewState.REVIEW, due = now + 1000),
            state("learning-due", ReviewState.LEARNING, due = now - 50),
            state("new-2", ReviewState.NEW),
            state("new-3", ReviewState.NEW)
        )
        val queue = ReviewQueuePlanner.plan(
            states = states,
            now = now,
            dailyNewLimit = 2,
            newIntroducedToday = 0
        )
        assertEquals(listOf("learning-due", "review-due", "new-1", "new-2"), queue)
    }

    @Test
    fun plan_respectsDailyNewLimitMinusIntroduced() {
        val states = listOf(
            state("new-1", ReviewState.NEW),
            state("new-2", ReviewState.NEW),
            state("new-3", ReviewState.NEW)
        )
        val queue = ReviewQueuePlanner.plan(
            states = states,
            now = now,
            dailyNewLimit = 2,
            newIntroducedToday = 1
        )
        assertEquals(listOf("new-1"), queue)
    }

    @Test
    fun plan_noNewWhenLimitReached() {
        val states = listOf(state("new-1", ReviewState.NEW))
        val queue = ReviewQueuePlanner.plan(
            states = states,
            now = now,
            dailyNewLimit = 2,
            newIntroducedToday = 2
        )
        assertEquals(emptyList<String>(), queue)
    }

    @Test
    fun plan_includeEarlyLearning_ignoresDueForLearningOnly() {
        val states = listOf(
            state("learning-later", ReviewState.LEARNING, due = now + 5000),
            state("relearning-later", ReviewState.RELEARNING, due = now + 2000),
            state("review-later", ReviewState.REVIEW, due = now + 1000),
            state("new-1", ReviewState.NEW)
        )
        val queue = ReviewQueuePlanner.plan(
            states = states,
            now = now,
            dailyNewLimit = 5,
            newIntroducedToday = 0,
            includeEarlyLearning = true
        )
        assertEquals(listOf("relearning-later", "learning-later", "new-1"), queue)
    }

    @Test
    fun plan_learningSortedByDue() {
        val states = listOf(
            state("l1", ReviewState.LEARNING, due = now - 10),
            state("l2", ReviewState.LEARNING, due = now - 100),
            state("l3", ReviewState.RELEARNING, due = now - 50)
        )
        val queue = ReviewQueuePlanner.plan(states, now, dailyNewLimit = 0, newIntroducedToday = 0)
        assertEquals(listOf("l2", "l3", "l1"), queue)
    }
}
