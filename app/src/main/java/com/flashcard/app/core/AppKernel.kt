package com.flashcard.app.core

import android.content.Context
import com.flashcard.app.core.annotate.AnnotationStore
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.core.db.AnnotationDao
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.db.PrefsMigrator
import com.flashcard.app.core.review.ReviewRepository
import com.flashcard.app.core.sync.OneDriveAuth
import com.flashcard.app.core.sync.OneDriveClient
import com.flashcard.app.core.sync.SyncCoordinator
import com.flashcard.app.core.sync.SyncEngine
import com.flashcard.app.core.sync.SyncStore
import com.flashcard.app.model.Card
import com.flashcard.app.model.CardsRepository
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * 内核入口：数据库、偏好迁移、内容层、卡片同步、复习仓库。
 */
class AppKernel private constructor(context: Context) {
    val database: AppDatabase = AppDatabase.get(context)
    val meta: MetaDao = MetaDao(database)
    val content: ContentStore = ContentStore.get(context)
    val deviceId: String
    val review: ReviewRepository
    val sync: SyncEngine
    val syncCoordinator: SyncCoordinator
    val oneDriveAuth: OneDriveAuth = OneDriveAuth(meta)
    val oneDrive: OneDriveClient = OneDriveClient(oneDriveAuth)
    val annotations: AnnotationStore = AnnotationStore(AnnotationDao(database))
    val cards: List<Card>

    /** 内容包应用后变化，界面据此重新读取卡片与脑图 */
    val contentRevision: StateFlow<Int> = content.revision

    init {
        PrefsMigrator.migrateIfNeeded(context, database)
        deviceId = meta.get("device_id")
            ?: UUID.randomUUID().toString().also { meta.put("device_id", it) }
        review = ReviewRepository(database, meta)
        sync = SyncEngine(SyncStore(database), content, meta, annotations)
        syncCoordinator = SyncCoordinator(context, sync, meta)
        cards = CardsRepository.load(context)
        sync.buildLocalSnapshot()
    }

    fun reloadCards(): List<Card> = FlashcardDao(database).loadCards()

    companion object {
        @Volatile
        private var instance: AppKernel? = null

        fun get(context: Context): AppKernel =
            instance ?: synchronized(this) {
                instance ?: AppKernel(context.applicationContext).also { instance = it }
            }
    }
}
