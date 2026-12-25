package com.flashcard.app.core.content

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.model.Card
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ContentManifest(
    val schemaVersion: Int,
    val contentVersion: Int,
    val contentHash: String,
    val generatedAt: String
) {
    fun toJson(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("contentVersion", contentVersion)
        put("contentHash", contentHash)
        put("generatedAt", generatedAt)
    }.toString(2)

    companion object {
        fun parse(text: String): ContentManifest? = try {
            val obj = JSONObject(text)
            ContentManifest(
                schemaVersion = obj.optInt("schemaVersion", 0),
                contentVersion = obj.optInt("contentVersion", 0),
                contentHash = obj.optString("contentHash"),
                generatedAt = obj.optString("generatedAt")
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class ContentRef(
    val contentVersion: Int,
    val contentHash: String
)

data class ContentImportResult(
    val applied: Boolean,
    val message: String
)

/**
 * 内容层（cards / concepts / relations）的本地存储与版本管理。
 * 同步包只携带 [ContentRef]，内容本体通过局域网或 OneDrive 以 zip 形式传输。
 */
class ContentStore private constructor(
    private val context: Context,
    private val db: AppDatabase,
    private val meta: MetaDao
) {
    private val dir = File(context.filesDir, DIR_NAME)

    /** 每次应用新内容包后递增，用于通知界面刷新卡片与脑图 */
    val revision = MutableStateFlow(0)

    fun localManifest(): ContentManifest? {
        val file = File(dir, MANIFEST_NAME)
        if (!file.exists()) return null
        return ContentManifest.parse(runCatching { file.readText() }.getOrDefault(""))
    }

    fun assetManifest(): ContentManifest? {
        val text = runCatching {
            context.assets.open(ASSET_MANIFEST_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return null
        return ContentManifest.parse(text)
    }

    fun currentRef(): ContentRef? = localManifest()?.let {
        ContentRef(it.contentVersion, it.contentHash)
    }

    fun readText(name: String): String {
        val file = File(dir, name)
        if (file.exists()) return file.readText()
        return context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun readBytes(name: String): ByteArray {
        val file = File(dir, name)
        if (file.exists()) return file.readBytes()
        return context.assets.open(name).use { it.readBytes() }
    }

    /** 启动时调用：本地没有内容或 APK 内置资产版本更新时，用资产写入本地内容。 */
    fun ensureSeeded() {
        val local = localManifest()
        val asset = assetManifest()
        if (local == null) {
            seedFromAssets(asset)
            return
        }
        if (asset != null && asset.contentVersion > local.contentVersion) {
            seedFromAssets(asset)
            return
        }
        // 上次应用中断等导致元数据与本地目录不一致时，用本地内容重新对齐数据库
        if (meta.get(KEY_HASH) != local.contentHash) {
            applyCardsToDb(readBytes(CARDS_NAME))
            meta.putAll(metaOf(local))
            revision.value = revision.value + 1
        }
    }

    /** 从系统文件选择器导入 build.py 生成的内容包 zip。 */
    fun importZip(input: InputStream): ContentImportResult {
        val files = HashMap<String, ByteArray>()
        var manifest: ContentManifest? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.substringAfterLast('/')
                if (entry.isDirectory) continue
                val bytes = zip.readBytes()
                when (name) {
                    MANIFEST_NAME -> manifest = ContentManifest.parse(bytes.toString(Charsets.UTF_8))
                    CARDS_NAME, CONCEPTS_NAME, RELATIONS_NAME -> files[name] = bytes
                }
                zip.closeEntry()
            }
        }
        val parsed = manifest ?: return ContentImportResult(false, "内容包缺少 manifest.json")
        if (parsed.schemaVersion != 1) {
            return ContentImportResult(false, "不支持的内容包版本（schemaVersion=${parsed.schemaVersion}）")
        }
        if (CONTENT_FILES.any { files[it] == null }) {
            return ContentImportResult(false, "内容包文件不完整")
        }
        if (contentDigest(files) != parsed.contentHash) {
            return ContentImportResult(false, "内容包校验失败（哈希不一致）")
        }
        val local = localManifest()
        if (!shouldApply(parsed, local)) {
            return ContentImportResult(false, "本地已是相同或更新的内容版本")
        }
        applyPack(files, parsed)
        return ContentImportResult(true, "已应用内容版本 ${parsed.contentVersion}")
    }

    /** 同步时对端内容更新则应用；返回是否真正应用。 */
    fun applyIfNewer(files: Map<String, ByteArray>, manifest: ContentManifest): Boolean {
        if (manifest.schemaVersion != 1) return false
        if (CONTENT_FILES.any { files[it] == null }) return false
        if (contentDigest(files) != manifest.contentHash) return false
        if (!shouldApply(manifest, localManifest())) return false
        applyPack(files, manifest)
        return true
    }

    /** 打包当前内容为 zip 字节（用于同步给对端）。 */
    fun exportZip(): ByteArray {
        val files = CONTENT_FILES.associateWith { readBytes(it) }
        val manifest = localManifest() ?: ContentManifest(1, 0, contentDigest(files), "")
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(MANIFEST_NAME))
            zip.write(manifest.toJson().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (name in CONTENT_FILES) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(files.getValue(name))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun seedFromAssets(asset: ContentManifest?) {
        val files = CONTENT_FILES.associateWith { name ->
            context.assets.open(name).use { it.readBytes() }
        }
        val manifest = asset ?: ContentManifest(1, 1, contentDigest(files), "")
        if (contentDigest(files) != manifest.contentHash) {
            // 资产哈希与 manifest 不一致时以实际文件重新计算，避免阻塞启动
            applyPack(files, manifest.copy(contentHash = contentDigest(files)))
        } else {
            applyPack(files, manifest)
        }
    }

    private fun shouldApply(incoming: ContentManifest, local: ContentManifest?): Boolean {
        if (local == null) return true
        if (incoming.contentVersion != local.contentVersion) {
            return incoming.contentVersion > local.contentVersion
        }
        if (incoming.contentHash == local.contentHash) return false
        return incoming.contentHash > local.contentHash
    }

    private fun applyPack(files: Map<String, ByteArray>, manifest: ContentManifest) {
        // 1. 先写临时目录，保证文件完整后再切换
        val tmp = File(context.filesDir, DIR_NAME + ".tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        for (name in CONTENT_FILES) {
            File(tmp, name).writeBytes(files.getValue(name))
        }
        File(tmp, MANIFEST_NAME).writeText(manifest.toJson())

        // 2. 更新卡片表（保留同 id 的 FSRS 状态，清理已移除卡片的状态，复习日志保留）
        applyCardsToDb(files.getValue(CARDS_NAME))

        // 3. 切换本地内容目录
        dir.deleteRecursively()
        if (!tmp.renameTo(dir)) {
            dir.mkdirs()
            tmp.copyRecursively(dir, overwrite = true)
            tmp.deleteRecursively()
        }

        // 4. 记录版本元数据并通知界面
        meta.putAll(metaOf(manifest))
        revision.value = revision.value + 1
    }

    private fun applyCardsToDb(cardsBytes: ByteArray) {
        val dao = FlashcardDao(db)
        dao.syncCards(parseCards(cardsBytes.toString(Charsets.UTF_8)), System.currentTimeMillis())
    }

    private fun metaOf(manifest: ContentManifest): Map<String, String> = mapOf(
        KEY_VERSION to manifest.contentVersion.toString(),
        KEY_HASH to manifest.contentHash,
        KEY_GENERATED_AT to manifest.generatedAt
    )

    private fun parseCards(text: String): List<Card> {
        val root = JSONObject(text)
        val deckId = root.optString("deck")
        val bookId = root.optString("bookId", "methodology")
        val array = root.getJSONArray("cards")
        return List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            Card(
                id = obj.optString("id"),
                title = obj.optString("title"),
                content = obj.optString("content"),
                prompt = obj.optString("prompt"),
                analysis = obj.optString("analysis").ifEmpty { obj.optString("content") },
                kind = obj.optString("kind", "概念"),
                chapter = obj.optString("chapter"),
                page = obj.optString("page"),
                source = obj.optString("source"),
                bookId = obj.optString("bookId", bookId),
                deckId = deckId,
                linksJson = obj.optJSONArray("links")?.toString() ?: "[]",
                clozeJson = obj.optJSONArray("cloze")?.toString() ?: "[]"
            )
        }
    }

    companion object {
        const val KEY_VERSION = "content_version"
        const val KEY_HASH = "content_hash"
        const val KEY_GENERATED_AT = "content_generated_at"

        private const val DIR_NAME = "content"
        private const val MANIFEST_NAME = "manifest.json"
        private const val ASSET_MANIFEST_NAME = "content_manifest.json"
        private const val CARDS_NAME = "cards.json"
        private const val CONCEPTS_NAME = "concepts.json"
        private const val RELATIONS_NAME = "relations.json"
        private val CONTENT_FILES = listOf(CARDS_NAME, CONCEPTS_NAME, RELATIONS_NAME)

        @Volatile
        private var instance: ContentStore? = null

        fun get(context: Context): ContentStore =
            instance ?: synchronized(this) {
                instance ?: ContentStore(
                    context.applicationContext,
                    AppDatabase.get(context),
                    MetaDao(AppDatabase.get(context))
                ).also { instance = it }
            }

        fun contentDigest(files: Map<String, ByteArray>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            for (name in CONTENT_FILES) {
                files[name]?.let { digest.update(it) }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            return "sha256:$hex"
        }
    }
}
