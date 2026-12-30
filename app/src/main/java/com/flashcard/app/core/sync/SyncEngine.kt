package com.flashcard.app.core.sync

import android.util.Log
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.annotate.AnnotationStore
import com.flashcard.app.core.content.ContentImportResult
import com.flashcard.app.core.content.ContentRef
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.fsrs.FsrsParams
import com.flashcard.app.model.ExamScheduleStore
import com.flashcard.app.model.ReadingProgress
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * 同步核心：构建本地快照、合并对端快照、交换内容包。
 * 传输层（局域网 / OneDrive）只需负责取回对端快照文本与内容包字节。
 */
class SyncEngine(
    private val store: SyncStore,
    private val content: ContentStore,
    private val meta: MetaDao,
    private val annotations: AnnotationStore,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** 收藏/销毁/眼睛计数等同步状态更新后递增，界面据此刷新 */
    val flagsRevision = MutableStateFlow(0L)

    private fun deviceId(): String = meta.get("device_id") ?: ""

    fun buildLocalSnapshot(): SyncSnapshot {
        store.ensureBaseline(deviceId())
        val snapshot = SyncSnapshot(
            deviceId = deviceId(),
            rev = meta.get(KEY_REV)?.toLongOrNull() ?: 0L,
            generatedAt = clock(),
            reviewLogs = store.loadLogs(),
            readingProgress = store.loadProgress(),
            contentRef = content.currentRef(),
            examSchedule = meta.get(ExamScheduleStore.KEY).orEmpty(),
            examScheduleUpdatedAt = examScheduleUpdatedAt(),
            bookmarkedIds = readStringSet(KEY_BOOKMARKED).sorted(),
            bookmarkedAt = readLongMap(KEY_BOOKMARKED_AT),
            destroyedIds = readStringSet(KEY_DESTROYED).sorted(),
            destroyedAt = readLongMap(KEY_DESTROYED_AT),
            seenCounts = readIntMap(KEY_SEEN_COUNTS),
            annotations = annotations.all().filter { !it.isInk }
        )
        Log.i(
            TAG,
            "local snapshot device=${snapshot.deviceId.take(8)} rev=${snapshot.rev} " +
                "reviewLogs=${snapshot.reviewLogs.size} progress=${snapshot.readingProgress.size} " +
                "content=${snapshot.contentRef?.contentVersion}/${snapshot.contentRef?.contentHash?.take(8)} " +
                "examChars=${snapshot.examSchedule.length} examUpdatedAt=${snapshot.examScheduleUpdatedAt} " +
                "bookmarks=${snapshot.bookmarkedIds.size} destroyed=${snapshot.destroyedIds.size} " +
                "seen=${snapshot.seenCounts.size} annotations=${snapshot.annotations.size}"
        )
        return snapshot
    }

    /** 文本标注按 id + updatedAt 合并，返回新增/更新的记录数（墨迹不参与同步） */
    private fun mergeLocalAnnotations(remote: SyncSnapshot): Int {
        val local = annotations.all().filter { !it.isInk }
        val remoteMarks = remote.annotations.filter { !it.isInk }
        val merged = SyncMerge.mergeAnnotations(local, remoteMarks)
        val localById = local.associateBy { it.id }
        val changed = ArrayList<AnnotationRecord>()
        for (record in merged) {
            val old = localById[record.id]
            if (old == null || old.updatedAt != record.updatedAt ||
                old.deleted != record.deleted || old.payload != record.payload
            ) {
                changed += record
            }
        }
        if (changed.isNotEmpty()) annotations.upsertFromSync(changed)
        return changed.size
    }

    /** 旧版本可能只写入考试 JSON 没有写时间戳，这里用 1 作为历史版本占位，后续编辑会写入真实时间 */
    private fun examScheduleUpdatedAt(): Long {
        val stored = meta.get(ExamScheduleStore.KEY_UPDATED_AT)?.toLongOrNull() ?: 0L
        if (stored > 0L) return stored
        return if (meta.get(ExamScheduleStore.KEY).orEmpty().isNotEmpty()) 1L else 0L
    }

    /** 考试时间安排按最后修改时间取新，对端更新时写回本机并通知界面刷新 */
    private fun mergeExamSchedule(remote: SyncSnapshot) {
        val localRaw = meta.get(ExamScheduleStore.KEY).orEmpty()
        val localUpdatedAt = examScheduleUpdatedAt()
        val remoteUpdatedAt = if (remote.examSchedule.isNotEmpty() && remote.examScheduleUpdatedAt <= 0L) {
            1L
        } else {
            remote.examScheduleUpdatedAt
        }
        val (pickedRaw, pickedAt) = SyncMerge.pickExamSchedule(
            localRaw = localRaw,
            localUpdatedAt = localUpdatedAt,
            remoteRaw = remote.examSchedule,
            remoteUpdatedAt = remoteUpdatedAt
        )
        val pickedUpdatedAt = if (pickedRaw.isNotEmpty() && pickedAt <= 0L) 1L else pickedAt
        if (pickedRaw != localRaw || pickedUpdatedAt != localUpdatedAt) {
            meta.put(ExamScheduleStore.KEY, pickedRaw)
            meta.put(ExamScheduleStore.KEY_UPDATED_AT, pickedUpdatedAt.toString())
            ExamScheduleStore.revision.value = ExamScheduleStore.revision.value + 1
        }
    }

    private fun readStringSet(key: String): Set<String> = runCatching {
        val array = JSONArray(meta.get(key) ?: "[]")
        buildSet {
            for (i in 0 until array.length()) {
                val id = array.optString(i)
                if (id.isNotEmpty()) add(id)
            }
        }
    }.getOrDefault(emptySet())

    private fun writeStringSet(key: String, ids: Set<String>) {
        meta.put(key, JSONArray(ids.sorted()).toString())
    }

    private fun readLongMap(key: String): Map<String, Long> = runCatching {
        val obj = JSONObject(meta.get(key) ?: "{}")
        val result = HashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            result[k] = obj.optLong(k, 0L)
        }
        result
    }.getOrDefault(emptyMap())

    private fun writeLongMap(key: String, map: Map<String, Long>) {
        val obj = JSONObject()
        map.toSortedMap().forEach { (id, at) -> obj.put(id, at) }
        meta.put(key, obj.toString())
    }

    private fun readIntMap(key: String): Map<String, Int> = runCatching {
        val obj = JSONObject(meta.get(key) ?: "{}")
        val result = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            result[k] = obj.optInt(k, 0)
        }
        result
    }.getOrDefault(emptyMap())

    private fun writeIntMap(key: String, map: Map<String, Int>) {
        val obj = JSONObject()
        map.toSortedMap().forEach { (id, count) -> obj.put(id, count) }
        meta.put(key, obj.toString())
    }

    private fun mergeLocalFlags(remote: SyncSnapshot): Triple<Int, Int, Int> {
        val localBookmarked = readStringSet(KEY_BOOKMARKED)
        val localBookmarkedAt = readLongMap(KEY_BOOKMARKED_AT)
        val localDestroyed = readStringSet(KEY_DESTROYED)
        val localDestroyedAt = readLongMap(KEY_DESTROYED_AT)
        val localSeen = readIntMap(KEY_SEEN_COUNTS)

        val (mergedBookmarked, mergedBookmarkedAt) = SyncMerge.mergeFlags(
            localBookmarked, localBookmarkedAt,
            remote.bookmarkedIds.toSet(), remote.bookmarkedAt
        )
        val (mergedDestroyed, mergedDestroyedAt) = SyncMerge.mergeFlags(
            localDestroyed, localDestroyedAt,
            remote.destroyedIds.toSet(), remote.destroyedAt
        )
        val mergedSeen = SyncMerge.mergeSeenCounts(localSeen, remote.seenCounts)

        var changed = false
        val bookmarksUpdated = (mergedBookmarked - localBookmarked).size + (localBookmarked - mergedBookmarked).size
        if (mergedBookmarked != localBookmarked || mergedBookmarkedAt != localBookmarkedAt) {
            writeStringSet(KEY_BOOKMARKED, mergedBookmarked)
            writeLongMap(KEY_BOOKMARKED_AT, mergedBookmarkedAt)
            changed = true
        }
        val destroyedUpdated = (mergedDestroyed - localDestroyed).size + (localDestroyed - mergedDestroyed).size
        if (mergedDestroyed != localDestroyed || mergedDestroyedAt != localDestroyedAt) {
            writeStringSet(KEY_DESTROYED, mergedDestroyed)
            writeLongMap(KEY_DESTROYED_AT, mergedDestroyedAt)
            changed = true
        }
        var seenUpdated = 0
        for (id in (localSeen.keys + mergedSeen.keys)) {
            if ((localSeen[id] ?: 0) != (mergedSeen[id] ?: 0)) seenUpdated++
        }
        if (mergedSeen != localSeen) {
            writeIntMap(KEY_SEEN_COUNTS, mergedSeen)
            changed = true
        }
        if (changed) flagsRevision.value = flagsRevision.value + 1
        return Triple(bookmarksUpdated, destroyedUpdated, seenUpdated)
    }

    fun encodeLocalSnapshot(): String = SyncCodec.encode(buildLocalSnapshot())

    fun bumpRev(): Long {
        val next = (meta.get(KEY_REV)?.toLongOrNull() ?: 0L) + 1L
        meta.put(KEY_REV, next.toString())
        return next
    }

    /** 合并对端快照；若对端内容包更新，返回 contentNewer=true 由调用方取回内容包 */
    fun mergeRemote(remote: SyncSnapshot): MergeOutcome {
        val localLogs = store.loadLogs()
        val localProgress = store.loadProgress()
        val mismatch = remote.schemaVersion != SyncMerge.SNAPSHOT_SCHEMA ||
            remote.fsrsVersion != SyncMerge.FSRS_VERSION

        val mergedProgress = SyncMerge.mergeProgress(localProgress, remote.readingProgress)
        val progressChanged = countProgressChanged(localProgress, mergedProgress)
        mergeExamSchedule(remote)
        val (bookmarksUpdated, destroyedUpdated, seenUpdated) = mergeLocalFlags(remote)
        val annotationsUpdated = mergeLocalAnnotations(remote)

        Log.i(
            TAG,
            "remote snapshot device=${remote.deviceId.take(8)} rev=${remote.rev} " +
                "reviewLogs=${remote.reviewLogs.size} progress=${remote.readingProgress.size} " +
                "content=${remote.contentRef?.contentVersion}/${remote.contentRef?.contentHash?.take(8)} " +
                "examChars=${remote.examSchedule.length} examUpdatedAt=${remote.examScheduleUpdatedAt} " +
                "bookmarks=${remote.bookmarkedIds.size} destroyed=${remote.destroyedIds.size} " +
                "seen=${remote.seenCounts.size} annotations=${remote.annotations.size} " +
                "annotationsUpdated=$annotationsUpdated mismatch=$mismatch"
        )
        SyncLog.add(
            "对端快照：日志 ${remote.reviewLogs.size}，进度 ${remote.readingProgress.size}，" +
                "收藏 ${remote.bookmarkedIds.size}，销毁 ${remote.destroyedIds.size}，" +
                "眼睛计数 ${remote.seenCounts.size}，标注 ${remote.annotations.size}，" +
                "考试字符 ${remote.examSchedule.length}",
            SyncLogLevel.DATA
        )
        if (mismatch) {
            // 版本不一致时仅同步阅读进度与收藏/销毁等轻量状态，不对日志做重放，避免状态分叉
            store.apply(localLogs, mergedProgress, emptyMap())
            Log.i(
                TAG,
                "merge schema mismatch: progressUpdated=$progressChanged " +
                    "bookmarksUpdated=$bookmarksUpdated destroyedUpdated=$destroyedUpdated seenUpdated=$seenUpdated"
            )
            return MergeOutcome(
                addedLogs = 0,
                progressUpdated = progressChanged,
                statesUpdated = 0,
                remoteContentRef = remote.contentRef,
                contentNewer = isNewerRef(remote.contentRef, content.currentRef()),
                schemaMismatch = true,
                bookmarksUpdated = bookmarksUpdated,
                destroyedUpdated = destroyedUpdated,
                seenUpdated = seenUpdated,
                annotationsUpdated = annotationsUpdated
            )
        }

        val mergedLogs = SyncMerge.mergeLogs(localLogs, remote.reviewLogs)
        val localIds = localLogs.mapTo(HashSet()) { it.id }
        val addedLogs = mergedLogs.count { it.id !in localIds }
        val states = SyncMerge.replayStates(mergedLogs, replayParams())
        store.apply(mergedLogs, mergedProgress, states)
        Log.i(
            TAG,
            "merge applied addedLogs=$addedLogs progressUpdated=$progressChanged " +
                "statesUpdated=${states.size} mergedLogs=${mergedLogs.size} " +
                "bookmarksUpdated=$bookmarksUpdated destroyedUpdated=$destroyedUpdated seenUpdated=$seenUpdated " +
                "contentNewer=${isNewerRef(remote.contentRef, content.currentRef())}"
        )
        return MergeOutcome(
            addedLogs = addedLogs,
            progressUpdated = progressChanged,
            statesUpdated = states.size,
            remoteContentRef = remote.contentRef,
            contentNewer = isNewerRef(remote.contentRef, content.currentRef()),
            schemaMismatch = false,
            bookmarksUpdated = bookmarksUpdated,
            destroyedUpdated = destroyedUpdated,
            seenUpdated = seenUpdated,
            annotationsUpdated = annotationsUpdated
        )
    }

    fun mergeRemoteText(text: String): MergeOutcome = mergeRemote(SyncCodec.decode(text))

    fun applyContentZip(zipBytes: ByteArray): ContentImportResult =
        content.importZip(ByteArrayInputStream(zipBytes))

    fun readContentZip(): ByteArray = content.exportZip()

    /** 重放卡片状态时沿用用户设置的期望保留率，避免与本机调度间隔偏差过大 */
    private fun replayParams(): FsrsParams {
        val retention = meta.get("review.desired_retention")?.toDoubleOrNull()?.coerceIn(0.7, 0.97) ?: 0.9
        return FsrsParams(desiredRetention = retention)
    }

    private fun countProgressChanged(
        local: List<ProgressEntry>,
        merged: List<ProgressEntry>
    ): Int {
        val localMap: Map<String, ReadingProgress> = local.associate { it.bookId to it.progress }
        return merged.count { entry ->
            val old = localMap[entry.bookId]
            old == null || old != entry.progress
        }
    }

    companion object {
        private const val TAG = "FlashSync"
        const val KEY_REV = "sync.rev"
        const val KEY_BOOKMARKED = "cards.bookmarked"
        const val KEY_BOOKMARKED_AT = "cards.bookmarked_at"
        const val KEY_DESTROYED = "cards.destroyed"
        const val KEY_DESTROYED_AT = "cards.destroyed_at"
        const val KEY_SEEN_COUNTS = "preview.seen_counts"

        fun isNewerRef(incoming: ContentRef?, local: ContentRef?): Boolean {
            if (incoming == null) return false
            if (local == null) return true
            if (incoming.contentVersion != local.contentVersion) {
                return incoming.contentVersion > local.contentVersion
            }
            if (incoming.contentHash == local.contentHash) return false
            return incoming.contentHash > local.contentHash
        }
    }
}
