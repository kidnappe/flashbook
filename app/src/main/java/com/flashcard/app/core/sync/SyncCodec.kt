package com.flashcard.app.core.sync

import com.flashcard.app.core.content.ContentRef
import com.flashcard.app.core.review.ReviewLog
import com.flashcard.app.model.ReadingProgress
import org.json.JSONArray
import org.json.JSONObject

/** 同步快照的 JSON 编解码 */
object SyncCodec {
    fun encode(snapshot: SyncSnapshot): String {
        val root = JSONObject()
        root.put("schemaVersion", snapshot.schemaVersion)
        root.put("fsrsVersion", snapshot.fsrsVersion)
        root.put("deviceId", snapshot.deviceId)
        root.put("rev", snapshot.rev)
        root.put("generatedAt", snapshot.generatedAt)
        snapshot.contentRef?.let { ref ->
            root.put("contentRef", JSONObject().apply {
                put("version", ref.contentVersion)
                put("hash", ref.contentHash)
            })
        }
        val logs = JSONArray()
        for (log in snapshot.reviewLogs) {
            logs.put(JSONObject().apply {
                put("id", log.id)
                put("cardId", log.cardId)
                put("rating", log.rating)
                put("stateBefore", log.stateBefore)
                put("stabilityBefore", log.stabilityBefore)
                put("difficultyBefore", log.difficultyBefore)
                put("stateAfter", log.stateAfter)
                put("stabilityAfter", log.stabilityAfter)
                put("difficultyAfter", log.difficultyAfter)
                put("reviewAt", log.reviewAt)
                put("elapsedMs", log.elapsedMs)
                put("deviceId", log.deviceId)
            })
        }
        root.put("reviewLogs", logs)
        val progress = JSONArray()
        for (entry in snapshot.readingProgress) {
            val p = entry.progress
            progress.put(JSONObject().apply {
                put("bookId", entry.bookId)
                if (p.anchor != null) put("anchor", p.anchor)
                put("blockIndex", p.blockIndex)
                put("percent", p.percent.toDouble())
                put("seconds", p.seconds)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("readingProgress", progress)
        if (snapshot.examSchedule.isNotEmpty()) {
            root.put("examSchedule", snapshot.examSchedule)
            root.put("examScheduleUpdatedAt", snapshot.examScheduleUpdatedAt)
        }
        root.put("bookmarkedIds", JSONArray(snapshot.bookmarkedIds.sorted()))
        root.put("bookmarkedAt", JSONObject().apply {
            snapshot.bookmarkedAt.toSortedMap().forEach { (id, at) -> put(id, at) }
        })
        root.put("destroyedIds", JSONArray(snapshot.destroyedIds.sorted()))
        root.put("destroyedAt", JSONObject().apply {
            snapshot.destroyedAt.toSortedMap().forEach { (id, at) -> put(id, at) }
        })
        root.put("seenCounts", JSONObject().apply {
            snapshot.seenCounts.toSortedMap().forEach { (id, count) -> put(id, count) }
        })
        return root.toString()
    }

    fun decode(text: String): SyncSnapshot {
        val root = JSONObject(text)
        val logs = ArrayList<ReviewLog>()
        root.optJSONArray("reviewLogs")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                logs += ReviewLog(
                    id = o.optString("id"),
                    cardId = o.optString("cardId"),
                    rating = o.optInt("rating", 3),
                    stateBefore = o.optInt("stateBefore", 0),
                    stabilityBefore = o.optDouble("stabilityBefore", 0.0),
                    difficultyBefore = o.optDouble("difficultyBefore", 0.0),
                    stateAfter = o.optInt("stateAfter", 0),
                    stabilityAfter = o.optDouble("stabilityAfter", 0.0),
                    difficultyAfter = o.optDouble("difficultyAfter", 0.0),
                    reviewAt = o.optLong("reviewAt", 0L),
                    elapsedMs = o.optLong("elapsedMs", 0L),
                    deviceId = o.optString("deviceId")
                )
            }
        }
        val progress = ArrayList<ProgressEntry>()
        root.optJSONArray("readingProgress")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val bookId = o.optString("bookId")
                if (bookId.isEmpty()) continue
                progress += ProgressEntry(
                    bookId = bookId,
                    progress = ReadingProgress(
                        anchor = if (o.has("anchor") && !o.isNull("anchor")) o.optString("anchor") else null,
                        blockIndex = o.optInt("blockIndex", -1),
                        percent = o.optDouble("percent", 0.0).toFloat().coerceIn(0f, 1f),
                        seconds = o.optLong("seconds", 0L),
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                )
            }
        }
        val refObj = root.optJSONObject("contentRef")
        val ref = refObj?.let {
            val version = it.optInt("version", -1)
            val hash = it.optString("hash")
            if (version >= 0 && hash.isNotEmpty()) ContentRef(version, hash) else null
        }
        val bookmarkedIds = readStringList(root.optJSONArray("bookmarkedIds"))
        val destroyedIds = readStringList(root.optJSONArray("destroyedIds"))
        return SyncSnapshot(
            schemaVersion = root.optInt("schemaVersion", 0),
            fsrsVersion = root.optInt("fsrsVersion", 0),
            deviceId = root.optString("deviceId"),
            rev = root.optLong("rev", 0L),
            generatedAt = root.optLong("generatedAt", 0L),
            reviewLogs = logs,
            readingProgress = progress,
            contentRef = ref,
            examSchedule = root.optString("examSchedule"),
            examScheduleUpdatedAt = root.optLong("examScheduleUpdatedAt", 0L),
            bookmarkedIds = bookmarkedIds,
            bookmarkedAt = readLongMap(root.optJSONObject("bookmarkedAt")),
            destroyedIds = destroyedIds,
            destroyedAt = readLongMap(root.optJSONObject("destroyedAt")),
            seenCounts = readIntMap(root.optJSONObject("seenCounts"))
        )
    }

    private fun readStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val id = array.optString(i)
            if (id.isNotEmpty()) result += id
        }
        return result
    }

    private fun readLongMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        val result = HashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = obj.optLong(key, 0L)
        }
        return result
    }

    private fun readIntMap(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val result = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = obj.optInt(key, 0)
        }
        return result
    }
}
