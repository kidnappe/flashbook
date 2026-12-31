package com.flashcard.app.core.annotate

import android.util.Base64
import android.util.Log
import androidx.ink.storage.decode
import androidx.ink.strokes.StrokeInputBatch
import com.flashcard.app.core.db.AnnotationDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 标注仓库：墨迹笔画与文本标注的本地读写、解码缓存与变更通知。
 * 墨迹默认使用自有 GZIP 二进制格式（Base64 存储），不依赖原生 Ink 编码，
 * 同时兼容读取历史版本写入的 Ink StrokeInputBatch（GZIP+protobuf）数据。
 */
class AnnotationStore(private val dao: AnnotationDao) {
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    private var cache: List<AnnotationRecord>? = null
    private val strokeCache = HashMap<String, InkStrokeData?>()

    @Synchronized
    fun all(): List<AnnotationRecord> {
        cache?.let { return it }
        val loaded = runCatching { dao.loadAll() }.getOrElse { error ->
            // 读取失败不缓存，避免一次异常导致后续一直读不到标注
            Log.e(TAG, "读取标注失败", error)
            return emptyList()
        }
        cache = loaded
        return loaded
    }

    @Synchronized
    fun reload() {
        cache = null
        strokeCache.clear()
        _revision.value = _revision.value + 1
    }

    fun ink(scope: String, targetId: String): List<AnnotationRecord> =
        all().filter {
            !it.deleted && it.kind == AnnotationKind.INK &&
                it.scope == scope && it.targetId == targetId
        }

    fun textMarks(scope: String, targetId: String): List<AnnotationRecord> =
        all().filter {
            !it.deleted && it.kind in AnnotationKind.TEXT_KINDS &&
                it.scope == scope && it.targetId == targetId
        }

    /**
     * 新增一条墨迹笔画，返回落库后的记录。
     * 使用自有二进制格式编码采样点，避开原生 Ink 校验/序列化失败导致整笔丢失。
     */
    @Synchronized
    fun addInkStroke(
        scope: String,
        targetId: String,
        anchor: String,
        blockIndex: Int,
        fallbackPage: Int,
        samples: List<InkSample>,
        brushKind: String,
        colorArgb: Int,
        brushSize: Float,
        brushEpsilon: Float,
        layerW: Float,
        layerH: Float,
        now: Long = System.currentTimeMillis()
    ): AnnotationRecord? {
        if (samples.isEmpty()) return null
        val payload = try {
            encodeSamples(samples)
        } catch (e: Throwable) {
            Log.e(TAG, "编码笔迹失败", e)
            throw IllegalStateException("编码笔迹失败：${e.javaClass.simpleName}: ${e.message}", e)
        }
        val record = AnnotationRecord(
            id = UUID.randomUUID().toString(),
            scope = scope,
            targetId = targetId,
            anchor = anchor,
            blockIndex = blockIndex,
            startOffset = fallbackPage,
            kind = AnnotationKind.INK,
            payload = payload,
            colorArgb = colorArgb,
            brushKind = brushKind,
            brushSize = brushSize,
            brushEpsilon = brushEpsilon,
            layerW = layerW,
            layerH = layerH,
            createdAt = now,
            updatedAt = now
        )
        try {
            dao.upsert(record)
        } catch (e: Throwable) {
            Log.e(TAG, "写入笔迹失败 id=${record.id} scope=$scope target=$targetId", e)
            throw e
        }
        strokeCache[record.id] = InkStrokeData(samples)
        cache = null
        _revision.value = _revision.value + 1
        return record
    }

    /** 新增一条文本标注（荧光/横线/圈选/文本批注） */
    @Synchronized
    fun addTextMark(
        scope: String,
        targetId: String,
        anchor: String,
        blockIndex: Int,
        start: Int,
        end: Int,
        kind: String,
        colorArgb: Int,
        payload: String = "",
        now: Long = System.currentTimeMillis()
    ): AnnotationRecord? {
        if (end <= start) return null
        val record = AnnotationRecord(
            id = UUID.randomUUID().toString(),
            scope = scope,
            targetId = targetId,
            anchor = anchor,
            blockIndex = blockIndex,
            startOffset = start,
            endOffset = end,
            kind = kind,
            payload = payload,
            colorArgb = colorArgb,
            createdAt = now,
            updatedAt = now
        )
        dao.upsert(record)
        cache = null
        _revision.value = _revision.value + 1
        return record
    }

    /** 修改已有文本批注的内容 */
    @Synchronized
    fun updateTextMarkPayload(
        id: String,
        payload: String,
        now: Long = System.currentTimeMillis()
    ): AnnotationRecord? {
        val existing = all().firstOrNull { it.id == id && !it.deleted } ?: return null
        val updated = existing.copy(payload = payload, updatedAt = now)
        dao.upsert(updated)
        cache = null
        _revision.value = _revision.value + 1
        return updated
    }

    /** 软删除（写入墓碑，供同步合并） */
    @Synchronized
    fun softDelete(ids: Collection<String>, now: Long = System.currentTimeMillis()) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val changed = ArrayList<AnnotationRecord>()
        for (record in all()) {
            if (record.id in idSet && !record.deleted) {
                changed += record.copy(deleted = true, updatedAt = now)
            }
        }
        if (changed.isEmpty()) return
        dao.upsertAll(changed)
        reload()
    }

    /** 恢复被删除的笔画（撤销橡皮擦） */
    @Synchronized
    fun restore(records: Collection<AnnotationRecord>, now: Long = System.currentTimeMillis()) {
        if (records.isEmpty()) return
        val restored = records.map { it.copy(deleted = false, updatedAt = now) }
        dao.upsertAll(restored)
        reload()
    }

    /** 同步合并结果落库 */
    @Synchronized
    fun upsertFromSync(records: List<AnnotationRecord>) {
        if (records.isEmpty()) return
        dao.upsertAll(records)
        reload()
    }

    /** 解码笔画采样（用于绘制与命中检测），失败返回 null */
    @Synchronized
    fun strokeOf(record: AnnotationRecord): InkStrokeData? {
        if (record.id in strokeCache) return strokeCache[record.id]
        val stroke = runCatching { decodeStroke(record.payload) }.getOrElse { error ->
            Log.e(TAG, "解码笔迹失败 id=${record.id}", error)
            null
        }
        strokeCache[record.id] = stroke
        return stroke
    }

    companion object {
        private const val TAG = "AnnotationStore"
        const val BRUSH_PEN = "pen"
        const val BRUSH_HIGHLIGHTER = "highlighter"
        const val BRUSH_BALLPOINT = "ballpoint"

        /** 自有墨迹格式头 "FINK" */
        private const val MAGIC = 0x46494E4B
        private const val FORMAT_VERSION = 1
        private const val MAX_SAMPLES = 2_000_000

        /** 编码：magic + 版本 + 点数 + 每个点 (x, y, pressure, time)，GZIP 后 Base64 */
        private fun encodeSamples(samples: List<InkSample>): String {
            val raw = ByteArrayOutputStream()
            DataOutputStream(raw).use { out ->
                out.writeInt(MAGIC)
                out.writeByte(FORMAT_VERSION)
                out.writeInt(samples.size)
                for (s in samples) {
                    out.writeFloat(s.x)
                    out.writeFloat(s.y)
                    out.writeFloat(s.pressure)
                    out.writeLong(s.timeMs)
                }
            }
            val gz = ByteArrayOutputStream()
            GZIPOutputStream(gz).use { it.write(raw.toByteArray()) }
            return Base64.encodeToString(gz.toByteArray(), Base64.NO_WRAP)
        }

        private fun decodeStroke(payload: String): InkStrokeData? {
            if (payload.isBlank()) return null
            val bytes = Base64.decode(payload, Base64.NO_WRAP)
            // 1. 自有格式：GZIP 解压后以 MAGIC 开头
            val decompressed = runCatching {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            }.getOrNull()
            if (decompressed != null && decompressed.size >= 9) {
                val buf = ByteBuffer.wrap(decompressed).order(ByteOrder.BIG_ENDIAN)
                if (buf.int == MAGIC) {
                    val version = buf.get().toInt() and 0xFF
                    if (version == FORMAT_VERSION && buf.remaining() >= 4) {
                        val count = buf.int
                        if (count in 0..MAX_SAMPLES && buf.remaining() >= count * 20) {
                            val samples = ArrayList<InkSample>(count)
                            for (i in 0 until count) {
                                samples += InkSample(buf.float, buf.float, buf.float, buf.long)
                            }
                            if (samples.isNotEmpty()) return InkStrokeData(samples)
                        }
                        return null
                    }
                }
            }
            // 2. 旧格式：Jetpack Ink StrokeInputBatch（GZIP+protobuf）
            val legacy = StrokeInputBatch.decode(ByteArrayInputStream(bytes))
            val count = legacy.size
            if (count <= 0) return null
            val samples = ArrayList<InkSample>(count)
            for (i in 0 until count) {
                val p = legacy.get(i)
                val pressure = if (p.hasPressure) p.pressure.coerceIn(0f, 1f) else 1f
                samples += InkSample(p.x, p.y, pressure, p.elapsedTimeMillis)
            }
            return InkStrokeData(samples)
        }
    }
}
