package com.flashcard.app.core

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.db.PrefsMigrator
import com.flashcard.app.core.review.ReviewRepository
import com.flashcard.app.model.Card
import com.flashcard.app.model.CardsRepository
import java.util.UUID

/**
 * 内核入口：数据库、偏好迁移、卡片同步、复习仓库。
 */
class AppKernel private constructor(context: Context) {
    val database: AppDatabase = AppDatabase.get(context)
    val meta: MetaDao = MetaDao(database)
    val deviceId: String
    val review: ReviewRepository
    val cards: List<Card>

    init {
        PrefsMigrator.migrateIfNeeded(context, database)
        deviceId = meta.get("device_id")
            ?: UUID.randomUUID().toString().also { meta.put("device_id", it) }
        review = ReviewRepository(database, meta)
        cards = CardsRepository.load(context)
    }

    companion object {
        @Volatile
        private var instance: AppKernel? = null

        fun get(context: Context): AppKernel =
            instance ?: synchronized(this) {
                instance ?: AppKernel(context.applicationContext).also { instance = it }
            }
    }
}
