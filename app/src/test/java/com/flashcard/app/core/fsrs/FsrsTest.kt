package com.flashcard.app.core.fsrs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {
    private val engine = FsrsEngine()

    @Test
    fun initialStability_matchesDefaultWeights() {
        assertEquals(0.212, engine.initStability(Rating.AGAIN), 1e-9)
        assertEquals(1.2931, engine.initStability(Rating.HARD), 1e-9)
        assertEquals(2.3065, engine.initStability(Rating.GOOD), 1e-9)
        assertEquals(8.2956, engine.initStability(Rating.EASY), 1e-9)
    }

    @Test
    fun initialDifficulty_decreasesWithBetterRating() {
        val again = engine.initDifficulty(Rating.AGAIN)
        val hard = engine.initDifficulty(Rating.HARD)
        val good = engine.initDifficulty(Rating.GOOD)
        val easy = engine.initDifficulty(Rating.EASY)
        assertTrue(again > hard)
        assertTrue(hard > good)
        assertTrue(good > easy)
        assertTrue(easy >= 1.0)
        assertTrue(again <= 10.0)
    }

    @Test
    fun intervalAtDesiredRetention_equalsRoundedStability() {
        assertEquals(10, engine.nextIntervalDays(10.0))
        assertEquals(21, engine.nextIntervalDays(21.0))
        assertEquals(1, engine.nextIntervalDays(0.4))
        assertEquals(1, engine.nextIntervalDays(0.0))
    }

    @Test
    fun forgettingCurve_atStability_isNinetyPercent() {
        val r = engine.retrievability(10.0, 10.0)
        assertEquals(0.9, r, 1e-6)
        assertTrue(engine.retrievability(30.0, 10.0) < r)
        assertTrue(engine.retrievability(1.0, 10.0) > r)
    }

    @Test
    fun nextState_newCard_usesInitialValues() {
        val state = engine.nextState(null, elapsedDays = 0, rating = Rating.GOOD)
        assertEquals(2.3065, state.stability, 1e-9)
        assertEquals(engine.initDifficulty(Rating.GOOD), state.difficulty, 1e-9)
    }

    @Test
    fun nextState_successfulRecall_increasesStability() {
        val before = MemoryState(2.3065, engine.initDifficulty(Rating.GOOD))
        val after = engine.nextState(before, elapsedDays = 2, rating = Rating.GOOD)
        assertTrue(after.stability > before.stability)
        assertTrue(after.difficulty in 1.0..10.0)
    }

    @Test
    fun nextState_failure_decreasesStability() {
        val before = MemoryState(10.0, 5.0)
        val after = engine.nextState(before, elapsedDays = 10, rating = Rating.AGAIN)
        assertTrue(after.stability < before.stability)
    }

    @Test
    fun nextState_hardGrowsLessThanGood() {
        val before = MemoryState(10.0, 5.0)
        val hard = engine.nextState(before, elapsedDays = 10, rating = Rating.HARD)
        val good = engine.nextState(before, elapsedDays = 10, rating = Rating.GOOD)
        val easy = engine.nextState(before, elapsedDays = 10, rating = Rating.EASY)
        assertTrue(hard.stability < good.stability)
        assertTrue(good.stability < easy.stability)
    }
}
