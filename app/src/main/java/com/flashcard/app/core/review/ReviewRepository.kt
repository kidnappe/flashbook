package com.flashcard.app.core.review

import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.fsrs.FsrsEngine
import com.flashcard.app.core.fsrs.FsrsParams
import com.flashcard.app.core.fsrs.Rating
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

data class ReviewLog(
    val id: String,
    val cardId: String,
    val rating: Int,
    val stateBefore: Int,
    val stabilityBefore: Double,
    val difficultyBefore: Double,
    val stateAfter: Int,
    val stabilityAfter: Double,
    val difficultyAfter: Double,
    val reviewAt: Long,
    val elapsedMs: Long,
    val deviceId: String
)

data class ReviewStats(
    val mastered: Int,
    val total: Int,
    val todayReviews: Int
)

data class RateResult(
    val state: CardState,
    val intervalDays: Int,
    val requeueSoon: Boolean
)

class ReviewRepository(
    private val db: AppDatabase,
    private val meta: MetaDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val params: FsrsParams = FsrsParams()
) {
    private val dao = FlashcardDao(db)
    private val engine = FsrsEngine(params)

    private val dailyNewLimitKey = "review.daily_new_limit"
    private val desiredRetentionKey = "review.desired_retention"

    val dailyNewLimit: Int
        get() = meta.get(dailyNewLimitKey)?.toIntOrNull()?.coerceIn(1, 200) ?: 20

    var desiredRetention: Double
        get() = meta.get(desiredRetentionKey)?.toDoubleOrNull()?.coerceIn(0.7, 0.97) ?: 0.9
        set(value) {
            meta.put(desiredRetentionKey, value.coerceIn(0.7, 0.97).toString())
        }

    val masteredMinIntervalDays: Int = 21

    private fun syncRetention() {
        params.desiredRetention = desiredRetention
    }

    fun stats(bookId: String, now: Long = clock()): ReviewStats {
        syncRetention()
        val states = dao.loadStates(bookId)
        val mastered = states.count {
            it.state == ReviewState.REVIEW &&
                engine.nextIntervalDays(it.stability) >= masteredMinIntervalDays
        }
        val (start, end) = dayBounds(now)
        return ReviewStats(
            mastered = mastered,
            total = dao.countCards(bookId),
            todayReviews = dao.countReviewsBetween(start, end, bookId)
        )
    }

    fun masteredIds(bookId: String): Set<String> {
        syncRetention()
        val ids = HashSet<String>()
        for (state in dao.loadStates(bookId)) {
            if (state.state == ReviewState.REVIEW &&
                engine.nextIntervalDays(state.stability) >= masteredMinIntervalDays
            ) {
                ids += state.cardId
            }
        }
        return ids
    }

    fun buildQueue(
        bookId: String,
        now: Long = clock(),
        includeEarlyLearning: Boolean = false,
        allowedIds: Set<String>? = null
    ): List<String> {
        syncRetention()
        val allStates = dao.loadStates(bookId)
        val states = if (allowedIds == null) allStates else allStates.filter { it.cardId in allowedIds }
        val (start, end) = dayBounds(now)
        val introduced = dao.countNewIntroducedBetween(start, end, bookId)
        return ReviewQueuePlanner.plan(
            states = states,
            now = now,
            dailyNewLimit = dailyNewLimit,
            newIntroducedToday = introduced,
            includeEarlyLearning = includeEarlyLearning
        )
    }

    /** 学习/重学中尚未到期的最早时间，用于等待页倒计时 */
    fun nextWaitingDue(
        bookId: String,
        now: Long = clock(),
        allowedIds: Set<String>? = null
    ): Long? {
        return dao.loadStates(bookId)
            .filter { allowedIds == null || it.cardId in allowedIds }
            .filter {
                (it.state == ReviewState.LEARNING || it.state == ReviewState.RELEARNING) &&
                    it.due > now
            }
            .minOfOrNull { it.due }
    }

    fun rate(
        cardId: String,
        rating: Rating,
        now: Long = clock(),
        elapsedMs: Long = 0L
    ): RateResult {
        syncRetention()
        val deviceId = meta.get("device_id") ?: ""
        val scheduled = db.inTransaction {
            val current = dao.loadState(cardId) ?: CardState(cardId)
            val result = ReviewScheduler.schedule(
                current = current,
                rating = rating,
                now = now,
                params = params,
                fuzz = true
            )
            dao.saveState(result.state, now)
            dao.insertLog(
                ReviewLog(
                    id = UUID.randomUUID().toString(),
                    cardId = cardId,
                    rating = rating.value,
                    stateBefore = current.state.value,
                    stabilityBefore = current.stability,
                    difficultyBefore = current.difficulty,
                    stateAfter = result.state.state.value,
                    stabilityAfter = result.state.stability,
                    difficultyAfter = result.state.difficulty,
                    reviewAt = now,
                    elapsedMs = elapsedMs,
                    deviceId = deviceId
                )
            )
            result
        }
        return RateResult(scheduled.state, scheduled.intervalDays, scheduled.requeueSoon)
    }

    private fun dayBounds(now: Long): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }
}
