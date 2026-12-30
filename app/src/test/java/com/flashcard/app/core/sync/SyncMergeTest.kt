package com.flashcard.app.core.sync

import com.flashcard.app.core.annotate.AnnotationKind
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.fsrs.FsrsEngine
import com.flashcard.app.core.fsrs.FsrsParams
import com.flashcard.app.core.review.ReviewLog
import com.flashcard.app.core.review.ReviewScheduler
import com.flashcard.app.core.review.ReviewState
import com.flashcard.app.model.ReadingProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {
    private fun log(
        id: String,
        cardId: String,
        rating: Int,
        stateBefore: Int,
        stateAfter: Int,
        stabilityAfter: Double,
        difficultyAfter: Double,
        reviewAt: Long,
        deviceId: String
    ) = ReviewLog(
        id = id,
        cardId = cardId,
        rating = rating,
        stateBefore = stateBefore,
        stabilityBefore = 0.0,
        difficultyBefore = 0.0,
        stateAfter = stateAfter,
        stabilityAfter = stabilityAfter,
        difficultyAfter = difficultyAfter,
        reviewAt = reviewAt,
        elapsedMs = 0L,
        deviceId = deviceId
    )

    @Test
    fun mergeLogs_dedupesById_andKeepsStableOrder() {
        val local = listOf(
            log("b", "C1", 3, 1, 2, 3.3, 4.5, 2000, "devA"),
            log("a", "C1", 1, 0, 1, 0.212, 5.0, 1000, "devA")
        )
        val remote = listOf(
            log("a", "C1", 1, 0, 1, 0.212, 5.0, 1000, "devA"),
            log("c", "C2", 3, 0, 2, 2.1, 4.8, 2000, "devB")
        )
        val merged = SyncMerge.mergeLogs(local, remote)
        assertEquals(listOf("a", "b", "c"), merged.map { it.id })
        // 幂等：再次合并不改变结果
        assertEquals(merged, SyncMerge.mergeLogs(merged, remote))
    }

    @Test
    fun mergeAnnotations_takesNewerUpdatedAt_includingTombstone() {
        val base = AnnotationRecord(
            id = "a1", scope = "book", targetId = "methodology",
            anchor = "a:ch1", blockIndex = 3, kind = AnnotationKind.INK,
            payload = "p1", createdAt = 100, updatedAt = 200
        )
        val deleted = base.copy(deleted = true, updatedAt = 300)
        val textMark = AnnotationRecord(
            id = "m1", scope = "book", targetId = "methodology",
            blockIndex = 5, startOffset = 2, endOffset = 6,
            kind = AnnotationKind.HIGHLIGHT, colorArgb = 0x66FFD54F,
            createdAt = 150, updatedAt = 150
        )
        val merged = SyncMerge.mergeAnnotations(listOf(base, textMark), listOf(deleted))
        assertEquals(2, merged.size)
        assertTrue(merged.first { it.id == "a1" }.deleted)
        // 反向合并与幂等合并结果一致
        assertEquals(merged, SyncMerge.mergeAnnotations(listOf(deleted), listOf(base, textMark)))
        assertEquals(merged, SyncMerge.mergeAnnotations(merged, listOf(deleted)))
    }

    @Test
    fun mergeProgress_picksLatestUpdatedAt() {
        val local = listOf(
            ProgressEntry("methodology", ReadingProgress("b00001", 10, 0.3f, 600L, 1000L))
        )
        val remote = listOf(
            ProgressEntry("methodology", ReadingProgress("b00002", 20, 0.6f, 900L, 2000L)),
            ProgressEntry("sociology", ReadingProgress(null, 0, 0.1f, 60L, 500L))
        )
        val merged = SyncMerge.mergeProgress(local, remote)
        assertEquals(2, merged.size)
        val methodology = merged.first { it.bookId == "methodology" }
        assertEquals(0.6f, methodology.progress.percent, 0.0001f)
        assertEquals(2000L, methodology.progress.updatedAt)
        // 反向合并得到相同结果
        assertEquals(merged, SyncMerge.mergeProgress(remote, local))
    }

    @Test
    fun mergeProgress_tieBreaksDeterministically() {
        val a = ProgressEntry("methodology", ReadingProgress("b00001", 10, 0.3f, 600L, 1000L))
        val b = ProgressEntry("methodology", ReadingProgress("b00002", 20, 0.5f, 600L, 1000L))
        assertEquals(SyncMerge.mergeProgress(listOf(a), listOf(b)), SyncMerge.mergeProgress(listOf(b), listOf(a)))
        val winner = SyncMerge.mergeProgress(listOf(a), listOf(b)).single()
        assertEquals(0.5f, winner.progress.percent, 0.0001f)
    }

    @Test
    fun replayStates_isOrderIndependent_andRebuildsDue() {
        val l1 = log("l1", "C1", 1, 0, 1, 0.212, 5.0, 1_000_000L, "devA")
        val l2 = log("l2", "C1", 3, 1, 2, 3.3, 4.5, 1_000_000L + 3_600_000L, "devA")
        val fromOrder1 = SyncMerge.replayStates(listOf(l1, l2))
        val fromOrder2 = SyncMerge.replayStates(listOf(l2, l1))
        assertEquals(fromOrder1, fromOrder2)

        val state = fromOrder1.getValue("C1")
        assertEquals(ReviewState.REVIEW, state.state)
        assertEquals(3.3, state.stability, 1e-9)
        assertEquals(4.5, state.difficulty, 1e-9)
        assertEquals(2, state.reps)
        assertEquals(0, state.lapses)
        val expectedInterval = FsrsEngine(FsrsParams()).nextIntervalDays(3.3)
        assertEquals(l2.reviewAt + expectedInterval * ReviewScheduler.DAY_MS, state.due)
    }

    @Test
    fun replayStates_againSetsTenMinuteDue_andCountsLapse() {
        val learn = log("l1", "C1", 3, 0, 2, 4.0, 4.0, 1_000_000L, "devA")
        val again = log("l2", "C1", 1, 2, 3, 1.5, 5.0, 2_000_000L, "devB")
        val state = SyncMerge.replayStates(listOf(learn, again)).getValue("C1")
        assertEquals(ReviewState.RELEARNING, state.state)
        assertEquals(2_000_000L + ReviewScheduler.AGAIN_STEP_MS, state.due)
        assertEquals(1, state.lapses)
        assertEquals(2, state.reps)
    }

    @Test
    fun pickExamSchedule_takesNewerAndConverges() {
        val a = "[{\"id\":\"1\",\"title\":\"A\"}]"
        val b = "[{\"id\":\"2\",\"title\":\"B\"}]"
        assertEquals(b to 2000L, SyncMerge.pickExamSchedule(a, 1000L, b, 2000L))
        assertEquals(b to 2000L, SyncMerge.pickExamSchedule(b, 2000L, a, 1000L))
        // 任一侧为空时取非空一侧
        assertEquals(a to 1000L, SyncMerge.pickExamSchedule(a, 1000L, "", 0L))
        assertEquals(b to 2000L, SyncMerge.pickExamSchedule("", 0L, b, 2000L))
        // 时间相同按字典序兜底，两端结果一致
        assertEquals(
            SyncMerge.pickExamSchedule(a, 500L, b, 500L),
            SyncMerge.pickExamSchedule(b, 500L, a, 500L)
        )
    }

    @Test
    fun replayStates_twoDevicesConvergeOnSameMergedLogs() {
        val devALog = log("a1", "C1", 3, 0, 2, 2.5, 4.6, 1_000_000L, "devA")
        val devBLog = log("b1", "C1", 3, 2, 2, 5.0, 4.2, 3_000_000L, "devB")
        val deviceAStates = SyncMerge.replayStates(SyncMerge.mergeLogs(listOf(devALog), listOf(devBLog)))
        val deviceBStates = SyncMerge.replayStates(SyncMerge.mergeLogs(listOf(devBLog), listOf(devALog)))
        assertEquals(deviceAStates, deviceBStates)
        assertTrue(deviceAStates.getValue("C1").reps == 2)
    }
}
