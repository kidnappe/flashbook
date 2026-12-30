package com.flashcard.app.core.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.flashcard.app.core.annotate.AnnotationRecord

/** 标注记录读写（墨迹笔画 + 文本标注） */
class AnnotationDao(private val db: AppDatabase) {

    fun loadAll(): List<AnnotationRecord> {
        val result = ArrayList<AnnotationRecord>()
        db.readableDatabase.query(
            AppDatabase.TABLE_ANNOTATIONS,
            COLUMNS,
            null, null, null, null,
            "created_at ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                result += AnnotationRecord(
                    id = id,
                    scope = cursor.getString(1) ?: "card",
                    targetId = cursor.getString(2) ?: "",
                    anchor = cursor.getString(3) ?: "",
                    blockIndex = cursor.getInt(4),
                    blockOffset = cursor.getInt(5),
                    startOffset = cursor.getInt(6),
                    endOffset = cursor.getInt(7),
                    kind = cursor.getString(8) ?: "ink",
                    payload = cursor.getString(9) ?: "",
                    colorArgb = cursor.getInt(10),
                    brushKind = cursor.getString(11) ?: "pen",
                    brushSize = cursor.getFloat(12),
                    brushEpsilon = cursor.getFloat(13),
                    layerW = cursor.getFloat(14),
                    layerH = cursor.getFloat(15),
                    createdAt = cursor.getLong(16),
                    updatedAt = cursor.getLong(17),
                    deleted = cursor.getInt(18) != 0
                )
            }
        }
        return result
    }

    fun upsert(record: AnnotationRecord) {
        val rowId = db.writableDatabase.insertWithOnConflict(
            AppDatabase.TABLE_ANNOTATIONS,
            null,
            valuesOf(record),
            SQLiteDatabase.CONFLICT_REPLACE
        )
        if (rowId == -1L) throw IllegalStateException("写入标注失败：${record.id}")
    }

    fun upsertAll(records: List<AnnotationRecord>) {
        if (records.isEmpty()) return
        db.inTransaction { database ->
            for (record in records) {
                val rowId = database.insertWithOnConflict(
                    AppDatabase.TABLE_ANNOTATIONS,
                    null,
                    valuesOf(record),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                if (rowId == -1L) throw IllegalStateException("写入标注失败：${record.id}")
            }
        }
    }

    private fun valuesOf(record: AnnotationRecord): ContentValues = ContentValues().apply {
        put("id", record.id)
        put("scope", record.scope)
        put("target_id", record.targetId)
        put("anchor", record.anchor)
        put("block_index", record.blockIndex)
        put("block_offset", record.blockOffset)
        put("start_offset", record.startOffset)
        put("end_offset", record.endOffset)
        put("kind", record.kind)
        put("payload", record.payload)
        put("color_argb", record.colorArgb)
        put("brush_kind", record.brushKind)
        put("brush_size", record.brushSize)
        put("brush_epsilon", record.brushEpsilon)
        put("layer_w", record.layerW)
        put("layer_h", record.layerH)
        put("created_at", record.createdAt)
        put("updated_at", record.updatedAt)
        put("deleted", if (record.deleted) 1 else 0)
    }

    companion object {
        private val COLUMNS = arrayOf(
            "id", "scope", "target_id", "anchor", "block_index", "block_offset",
            "start_offset", "end_offset", "kind", "payload", "color_argb",
            "brush_kind", "brush_size", "brush_epsilon", "layer_w", "layer_h",
            "created_at", "updated_at", "deleted"
        )
    }
}
