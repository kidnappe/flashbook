package com.flashcard.app.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

enum class HapticLevel(val id: String, val label: String, val desc: String) {
    OFF("off", "无", "关闭所有震动反馈"),
    LOW("low", "少", "仅确认、越界等关键操作震动"),
    MEDIUM("medium", "标准", "按钮、切换、滚动刻度均有反馈"),
    HIGH("high", "多", "标准基础上增加拖拽过程的密集刻度");

    companion object {
        fun fromId(id: String?): HapticLevel = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/**
 * 全局触感反馈，按操作语义分级：
 * - tick：拖动轮转经过新条目时的轻刻度
 * - tap：普通点击（按钮、开关、展开/收起、翻卡、切换选项）
 * - snap：选中/吸附落位（轮转松手吸附、侧边卡片归位、目录跳转）
 * - confirm：主要操作确认（评分、打开书籍/原文）
 * - reject：到达边界或操作无效
 * 震动挡位 HapticLevel 控制触发次数（不是强度）。
 */
class AppHaptics(context: Context) {
    companion object {
        @Volatile
        var level: HapticLevel = HapticLevel.MEDIUM
    }

    private enum class Kind { TICK, TAP, SNAP, CONFIRM, REJECT }

    val isHigh: Boolean get() = level == HapticLevel.HIGH

    private fun allow(kind: Kind): Boolean = when (level) {
        HapticLevel.OFF -> false
        HapticLevel.LOW -> kind == Kind.CONFIRM || kind == Kind.REJECT
        HapticLevel.MEDIUM, HapticLevel.HIGH -> true
    }
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    private val hasVibrator = vibrator?.hasVibrator() == true
    private val hasAmplitude = vibrator?.hasAmplitudeControl() == true
    private var lastSettingCheck = 0L
    private var settingEnabled = true

    private fun enabled(): Boolean {
        if (!hasVibrator) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastSettingCheck > 1500L) {
            settingEnabled = runCatching {
                Settings.System.getInt(
                    appContext.contentResolver,
                    Settings.System.HAPTIC_FEEDBACK_ENABLED,
                    1
                ) != 0
            }.getOrDefault(true)
            lastSettingCheck = now
        }
        return settingEnabled
    }

    private fun oneShot(durationMs: Long, amplitude: Int) {
        if (!enabled()) return
        val v = vibrator ?: return
        runCatching {
            val effect = if (hasAmplitude) {
                VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255))
            } else {
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            v.vibrate(effect)
        }
    }

    private fun waveform(timings: LongArray, amplitudes: IntArray) {
        if (!enabled()) return
        val v = vibrator ?: return
        runCatching {
            val effect = if (hasAmplitude) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        }
    }

    fun tick() {
        if (allow(Kind.TICK)) oneShot(8L, 55)
    }

    fun tap() {
        if (allow(Kind.TAP)) oneShot(12L, 90)
    }

    fun snap() {
        if (allow(Kind.SNAP)) oneShot(18L, 140)
    }

    fun confirm() {
        if (allow(Kind.CONFIRM)) oneShot(24L, 185)
    }

    fun reject() {
        if (allow(Kind.REJECT)) waveform(
            longArrayOf(0L, 12L, 70L, 12L),
            intArrayOf(0, 130, 0, 75)
        )
    }
}

@Composable
fun rememberHaptics(): AppHaptics {
    val context = LocalContext.current
    return remember(context) { AppHaptics(context) }
}
