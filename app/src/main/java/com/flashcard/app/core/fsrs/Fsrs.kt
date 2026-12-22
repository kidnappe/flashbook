package com.flashcard.app.core.fsrs

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

/** 评分：1=忘记了 2=模糊 3=认识 4=简单（UI 暂只用到前三个） */
enum class Rating(val value: Int) {
    AGAIN(1), HARD(2), GOOD(3), EASY(4);

    companion object {
        fun fromValue(value: Int): Rating = entries.firstOrNull { it.value == value } ?: GOOD
    }
}

/** 记忆状态：稳定性（天）与难度（1..10） */
data class MemoryState(
    val stability: Double,
    val difficulty: Double
)

/** FSRS-6 参数 */
class FsrsParams(
    val weights: DoubleArray = DEFAULT_WEIGHTS.copyOf(),
    val desiredRetention: Double = 0.9,
    val maximumIntervalDays: Int = 36500,
    val enableShortTerm: Boolean = true
) {
    companion object {
        /** FSRS-6 官方默认权重（21 个） */
        val DEFAULT_WEIGHTS: DoubleArray = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666,
            0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542
        )
    }
}

/**
 * FSRS-6 纯算法实现，公式与 open-spaced-repetition/ts-fsrs 的 fsrs-6 模型一致。
 * 无 Android 依赖，可直接 JVM 单测。
 */
class FsrsEngine(val params: FsrsParams = FsrsParams()) {
    private val w = params.weights
    private val decay = -w[20]
    private val factor = exp(ln(0.9) / decay) - 1.0

    /** 遗忘曲线：距离上次复习 [elapsedDays] 天后的可提取概率 */
    fun retrievability(elapsedDays: Double, stability: Double): Double {
        if (stability <= 0.0) return 0.0
        return (1.0 + factor * elapsedDays / stability).pow(decay)
    }

    fun initStability(rating: Rating): Double =
        w[rating.value - 1].coerceIn(S_MIN, S_MAX)

    fun initDifficulty(rating: Rating): Double =
        (w[4] - exp((rating.value - 1) * w[5]) + 1.0).coerceIn(D_MIN, D_MAX)

    /** 由稳定性换算下次间隔天数 */
    fun nextIntervalDays(stability: Double): Int {
        if (stability <= 0.0) return 1
        val raw = stability / factor * (params.desiredRetention.pow(1.0 / decay) - 1.0)
        return raw.roundToLong().coerceIn(1L, params.maximumIntervalDays.toLong()).toInt()
    }

    /**
     * 根据本次评分更新记忆状态。
     * [current] 为 null 或 (0,0) 表示新卡；[elapsedDays] 为距上次复习的整天数。
     */
    fun nextState(current: MemoryState?, elapsedDays: Int, rating: Rating): MemoryState {
        val d = current?.difficulty ?: 0.0
        val s = current?.stability ?: 0.0
        if (d == 0.0 && s == 0.0) {
            return MemoryState(initStability(rating), initDifficulty(rating))
        }
        val r = retrievability(elapsedDays.toDouble(), s)
        val newS = when {
            elapsedDays == 0 && params.enableShortTerm -> nextShortTermStability(s, rating)
            rating == Rating.AGAIN -> {
                val sAfterFail = nextForgetStability(d, s, r)
                val nextSMin = s / exp(w[17] * w[18])
                nextSMin.coerceIn(S_MIN, sAfterFail)
            }
            else -> nextRecallStability(d, s, r, rating)
        }
        return MemoryState(newS, nextDifficulty(d, rating))
    }

    private fun nextDifficulty(d: Double, rating: Rating): Double {
        val deltaD = -w[6] * (rating.value - 3)
        val damped = deltaD * (10.0 - d) / 9.0
        val nextD = d + damped
        val reverted = w[7] * initDifficulty(Rating.EASY) + (1.0 - w[7]) * nextD
        return reverted.coerceIn(D_MIN, D_MAX)
    }

    private fun nextRecallStability(d: Double, s: Double, r: Double, rating: Rating): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        val value = s * (
            1.0 + exp(w[8]) * (11.0 - d) * s.pow(-w[9]) *
                (exp((1.0 - r) * w[10]) - 1.0) * hardPenalty * easyBonus
            )
        return value.coerceIn(S_MIN, S_MAX)
    }

    private fun nextForgetStability(d: Double, s: Double, r: Double): Double {
        val value = w[11] * d.pow(-w[12]) * ((s + 1.0).pow(w[13]) - 1.0) * exp((1.0 - r) * w[14])
        return value.coerceIn(S_MIN, S_MAX)
    }

    private fun nextShortTermStability(s: Double, rating: Rating): Double {
        val sinc = s.pow(-w[19]) * exp(w[17] * (rating.value - 3 + w[18]))
        val masked = if (rating.value >= Rating.HARD.value) maxOf(sinc, 1.0) else sinc
        return (s * masked).coerceIn(S_MIN, S_MAX)
    }

    private companion object {
        const val S_MIN = 0.001
        const val S_MAX = 36500.0
        const val D_MIN = 1.0
        const val D_MAX = 10.0
    }
}
