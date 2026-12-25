package com.flashcard.app.model

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.MetaDao
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** 一场考试的时间安排（支持开始-结束时间段） */
data class ExamEntry(
    val id: String,
    val title: String,
    val date: String, // yyyy-MM-dd
    val time: String, // 开始时间 HH:mm
    val endTime: String = "", // 结束时间 HH:mm；为空时按默认时长推导
    val note: String = ""
) {
    fun localDate(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

    fun localTime(): LocalTime =
        runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(9, 0))

    fun localEndTime(): LocalTime? = runCatching { LocalTime.parse(endTime) }.getOrNull()

    /** 有效的结束时间字符串，老数据或非法值回退为开始时间 + 2 小时 */
    fun resolvedEndTime(): String =
        localEndTime()?.let { endTime } ?: defaultExamEndTime(time)

    /** 形如 09:00–11:00，无有效时间段时只显示开始时间 */
    fun timeRange(): String {
        val end = resolvedEndTime()
        return if (end.isBlank() || end == time) time else "$time–$end"
    }
}

/** 默认考试结束时间：开始时间后 2 小时，跨天则收敛到 23:59 */
fun defaultExamEndTime(start: String): String {
    val parsed = runCatching { LocalTime.parse(start) }.getOrDefault(LocalTime.of(9, 0))
    val end = parsed.plusHours(2)
    return if (end.isBefore(parsed)) "23:59" else "%02d:%02d".format(end.hour, end.minute)
}

object ExamScheduleStore {
    const val KEY = "ui.exam_schedule"
    const val KEY_UPDATED_AT = "ui.exam_schedule_updated_at"

    /** 本机编辑或同步写入后递增，界面据此重新加载考试安排 */
    val revision = MutableStateFlow(0)

    fun load(context: Context): List<ExamEntry> {
        val raw = runCatching { MetaDao(AppDatabase.get(context)).get(KEY) }.getOrNull()
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val date = obj.optString("date").trim()
                    if (title.isEmpty() || date.isEmpty()) continue
                    val start = obj.optString("time").ifBlank { "09:00" }
                    val end = obj.optString("endTime").ifBlank { defaultExamEndTime(start) }
                    add(
                        ExamEntry(
                            id = obj.optString("id").ifBlank { "${date}_${title.hashCode()}" },
                            title = title,
                            date = date,
                            time = start,
                            endTime = end,
                            note = obj.optString("note")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, entries: List<ExamEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("date", entry.date)
                    put("time", entry.time)
                    put("endTime", entry.resolvedEndTime())
                    put("note", entry.note)
                }
            )
        }
        runCatching {
            val meta = MetaDao(AppDatabase.get(context))
            meta.put(KEY, arr.toString())
            meta.put(KEY_UPDATED_AT, System.currentTimeMillis().toString())
        }
        revision.value = revision.value + 1
    }
}

private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 例：12月31日 周四 */
fun formatExamDate(date: LocalDate): String {
    val weekday = WEEKDAYS[date.dayOfWeek.value - 1]
    return "${date.monthValue}月${date.dayOfMonth}日 $weekday"
}

/** 例：12月31日 */
fun formatExamDateShort(date: LocalDate): String =
    "${date.monthValue}月${date.dayOfMonth}日"
