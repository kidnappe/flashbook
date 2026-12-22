package com.flashcard.app.core.review

/**
 * 今日队列规划（纯逻辑）：
 * 1. 到期的 Learning / Relearning
 * 2. 到期的 Review
 * 3. 新卡（受每日上限约束，保持输入顺序）
 */
object ReviewQueuePlanner {
    fun plan(
        states: List<CardState>,
        now: Long,
        dailyNewLimit: Int,
        newIntroducedToday: Int,
        includeEarlyLearning: Boolean = false
    ): List<String> {
        val learning = states
            .filter {
                (it.state == ReviewState.LEARNING || it.state == ReviewState.RELEARNING) &&
                    (includeEarlyLearning || it.due <= now)
            }
            .sortedBy { it.due }
        val review = states
            .filter { it.state == ReviewState.REVIEW && it.due <= now }
            .sortedBy { it.due }
        val newAllow = (dailyNewLimit - newIntroducedToday).coerceAtLeast(0)
        val newCards = states.filter { it.state == ReviewState.NEW }.take(newAllow)
        return (learning + review + newCards).map { it.cardId }
    }
}
