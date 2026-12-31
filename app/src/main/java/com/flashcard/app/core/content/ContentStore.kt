package com.flashcard.app.core.content

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.review.CardState
import com.flashcard.app.model.Card
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream

data class BookPackEntry(
    val bookVersion: Int,
    val contentHash: String,
    val files: List<String>
)

data class ContentManifest(
    val schemaVersion: Int,
    val contentVersion: Int,
    val contentHash: String,
    val generatedAt: String,
    val scope: String,
    val bookIds: List<String>,
    val books: Map<String, BookPackEntry>,
    val files: List<String>
) {
    fun toJson(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("contentVersion", contentVersion)
        put("generatedAt", generatedAt)
        put("scope", scope)
        put("bookIds", JSONArray(bookIds))
        put("books", JSONObject().apply {
            for ((id, entry) in books) {
                put(id, JSONObject().apply {
                    put("bookVersion", entry.bookVersion)
                    put("contentHash", entry.contentHash)
                    put("files", JSONArray(entry.files))
                })
            }
        })
        put("files", JSONArray(files))
        put("contentHash", contentHash)
    }.toString(2)

    companion object {
        private fun parseFiles(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return List(array.length()) { array.optString(it) }.filter { it.isNotBlank() }
        }

        fun parse(text: String): ContentManifest? = try {
            val obj = JSONObject(text)
            val booksObj = obj.optJSONObject("books")
            val books = LinkedHashMap<String, BookPackEntry>()
            if (booksObj != null) {
                val keys = booksObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entryObj = booksObj.optJSONObject(key) ?: continue
                    books[key] = BookPackEntry(
                        bookVersion = entryObj.optInt("bookVersion", 0),
                        contentHash = entryObj.optString("contentHash"),
                        files = parseFiles(entryObj.optJSONArray("files"))
                    )
                }
            }
            ContentManifest(
                schemaVersion = obj.optInt("schemaVersion", 0),
                contentVersion = obj.optInt("contentVersion", 0),
                contentHash = obj.optString("contentHash"),
                generatedAt = obj.optString("generatedAt"),
                scope = obj.optString("scope", "full"),
                bookIds = parseFiles(obj.optJSONArray("bookIds")),
                books = books,
                files = parseFiles(obj.optJSONArray("files"))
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

data class DeletedBookSnapshot(
    val bookId: String,
    val entry: BookPackEntry,
    val files: Map<String, ByteArray>,
    val cardStates: List<CardState>
)

/**
 * 内容包存储：
 * - 书架信息（shelf.json）属于 App，不在内容包内；
 * - 每本教材的元数据、封面、正文、卡片、概念、关系、习题、客观题、考试文档归属
 *   content/books/<bookId>/；
 * - manifest schema 3 支持整包（scope=full）与单书/多书增量包（scope=books），
 *   增量导入按 bookVersion + contentHash 合并，不会覆盖其他教材。
 */
class ContentStore private constructor(
    private val context: Context,
    private val db: AppDatabase,
    private val meta: MetaDao
) {
    private val dir = File(context.filesDir, DIR_NAME)

    /** 每次应用新内容包后递增，用于通知界面刷新 */
    val revision = MutableStateFlow(0)

    fun localManifest(): ContentManifest? {
        val file = File(dir, MANIFEST_NAME)
        if (!file.exists()) return null
        return ContentManifest.parse(runCatching { file.readText() }.getOrDefault(""))
    }

    fun assetManifest(): ContentManifest? {
        val text = runCatching {
            context.assets.open("$ASSET_ROOT/$MANIFEST_NAME").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return null
        return ContentManifest.parse(text)
    }

    fun currentRef(): ContentRef? = localManifest()?.let {
        ContentRef(it.contentVersion, it.contentHash)
    }

    fun exists(relative: String): Boolean =
        File(dir, relative).exists() || runCatching { context.assets.open("$ASSET_ROOT/$relative").use { true } }.getOrDefault(false)

    fun readText(relative: String): String {
        val file = File(dir, relative)
        if (file.exists()) return file.readText()
        return context.assets.open("$ASSET_ROOT/$relative").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun readTextOrNull(relative: String): String? = runCatching { readText(relative) }.getOrNull()

    fun readBytes(relative: String): ByteArray {
        val file = File(dir, relative)
        if (file.exists()) return file.readBytes()
        return context.assets.open("$ASSET_ROOT/$relative").use { it.readBytes() }
    }

    /** 读取内容包内封面图（books/<bookId>/cover.jpg|jpeg|png|webp），缺失时返回 null。 */
    fun coverImageBytes(bookId: String): ByteArray? {
        for (ext in listOf("jpg", "jpeg", "png", "webp")) {
            val relative = "books/$bookId/cover.$ext"
            if (!exists(relative)) continue
            runCatching { return readBytes(relative) }
        }
        return null
    }

    /** 启动时调用：本地缺失、schema 升级或内置整包版本更新时，用资产内容包写入本地。 */
    fun ensureSeeded() {
        val local = localManifest()
        val asset = assetManifest()
        if (local == null || local.schemaVersion != PACK_SCHEMA_VERSION || local.files.isEmpty()) {
            seedFromAssets(asset)
            return
        }
        if (asset != null && asset.contentVersion > local.contentVersion) {
            seedFromAssets(asset)
            return
        }
        if (asset != null && upgradeBooksFromAssets(asset, local)) {
            return
        }
        if (meta.get(KEY_HASH) != local.contentHash) {
            val bytes = local.files.associateWith { readBytes(it) }
            syncCardsFromBytes(
                bytes.filterKeys { isBookCardsFile(it) }
                    .toSortedMap()
                    .values
                    .toList()
            )
            meta.putAll(metaOf(local))
            revision.value = revision.value + 1
        }
    }

    /**
     * 本地版本可能因删除/恢复书籍而高于 APK 内置版本（contentVersion 递增），
     * 此时按书目粒度比较 bookVersion/hash，只升级内置包中确实更新的教材，保留其他书目与本地删除状态。
     */
    private fun upgradeBooksFromAssets(asset: ContentManifest, local: ContentManifest): Boolean {
        val upgradedBooks = local.books.toMutableMap()
        val assetBytes = HashMap<String, ByteArray>()
        var upgraded = false
        for ((bookId, assetEntry) in asset.books) {
            val localEntry = local.books[bookId] ?: continue
            val newer = assetEntry.bookVersion > localEntry.bookVersion ||
                (assetEntry.bookVersion == localEntry.bookVersion &&
                    assetEntry.contentHash != localEntry.contentHash &&
                    assetEntry.contentHash > localEntry.contentHash)
            if (!newer) continue
            for (name in assetEntry.files) {
                assetBytes[name] = context.assets.open("$ASSET_ROOT/$name").use { it.readBytes() }
            }
            upgradedBooks[bookId] = assetEntry
            upgraded = true
        }
        if (!upgraded) return false

        val mergedFiles = upgradedBooks.values.flatMap { it.files }.distinct().sorted()
        val mergedBytes = HashMap<String, ByteArray>()
        for (name in mergedFiles) {
            mergedBytes[name] = assetBytes[name] ?: readBytes(name)
        }
        val updated = ContentManifest(
            schemaVersion = PACK_SCHEMA_VERSION,
            contentVersion = local.contentVersion + 1,
            contentHash = contentDigest(mergedBytes, mergedFiles),
            generatedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            scope = "full",
            bookIds = upgradedBooks.keys.sorted(),
            books = upgradedBooks.toSortedMap(),
            files = mergedFiles
        )
        applyPack(mergedBytes, updated)
        return true
    }

    /** 从系统文件选择器导入内容包 zip：整包替换或按书合并。 */
    fun importZip(input: InputStream): ContentImportResult {
        val entries = HashMap<String, ByteArray>()
        var manifest: ContentManifest? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                val name = entry.name.removePrefix("/").replace('\\', '/')
                val bytes = zip.readBytes()
                if (name == MANIFEST_NAME) {
                    manifest = ContentManifest.parse(bytes.toString(Charsets.UTF_8))
                } else {
                    entries[name] = bytes
                }
                zip.closeEntry()
            }
        }
        val parsed = manifest ?: return ContentImportResult(false, "内容包缺少 manifest.json")
        validateManifest(parsed, entries)?.let { return ContentImportResult(false, it) }

        var local = localManifest()
        if (local == null || local.schemaVersion != PACK_SCHEMA_VERSION || local.files.isEmpty()) {
            ensureSeeded()
            local = localManifest()
        }
        if (parsed.scope == "books") {
            return mergeBookPack(parsed, entries, local)
        }
        if (!shouldApply(parsed, local)) {
            return ContentImportResult(false, "本地已是相同或更新的内容版本")
        }
        val files = parsed.files.associateWith { entries.getValue(it) }
        applyPack(files, parsed)
        return ContentImportResult(true, "已应用内容版本 ${parsed.contentVersion}")
    }

    /** 单独删除一本书：只移除该书的文件与书目记录，其他书保持不变；返回用于撤销的快照。 */
    fun deleteBook(bookId: String): DeletedBookSnapshot? {
        ensureSeeded()
        val local = localManifest() ?: return null
        val entry = local.books[bookId] ?: return null
        val snapshot = DeletedBookSnapshot(
            bookId = bookId,
            entry = entry,
            files = entry.files.associateWith { readBytes(it) },
            cardStates = FlashcardDao(db).loadStates(bookId)
        )
        val remainingBooks = local.books.filterKeys { it != bookId }.toSortedMap()
        val remainingFiles = remainingBooks.values.flatMap { it.files }.distinct().sorted()
        val remainingBytes = remainingFiles.associateWith { readBytes(it) }
        val updated = ContentManifest(
            schemaVersion = PACK_SCHEMA_VERSION,
            contentVersion = local.contentVersion + 1,
            contentHash = contentDigest(remainingBytes, remainingFiles),
            generatedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            scope = "full",
            bookIds = remainingBooks.keys.toList(),
            books = remainingBooks,
            files = remainingFiles
        )
        applyPack(remainingBytes, updated)
        return snapshot
    }

    /** 撤销删除：把快照中的书与卡片复习状态恢复到本地内容包。 */
    fun restoreDeletedBook(snapshot: DeletedBookSnapshot): ContentImportResult {
        ensureSeeded()
        val local = localManifest() ?: return ContentImportResult(false, "本地没有内容包")
        if (snapshot.bookId in local.books) return ContentImportResult(false, "教材已在书架中")
        val books = (local.books + (snapshot.bookId to snapshot.entry)).toSortedMap()
        val names = books.values.flatMap { it.files }.distinct().sorted()
        val bytes = HashMap<String, ByteArray>()
        for (name in names) {
            val data = snapshot.files[name] ?: runCatching { readBytes(name) }.getOrNull()
                ?: return ContentImportResult(false, "教材文件缺失")
            bytes[name] = data
        }
        val updated = ContentManifest(
            schemaVersion = PACK_SCHEMA_VERSION,
            contentVersion = local.contentVersion + 1,
            contentHash = contentDigest(bytes, names),
            generatedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            scope = "full",
            bookIds = books.keys.toList(),
            books = books,
            files = names
        )
        applyPack(bytes, updated)
        val dao = FlashcardDao(db)
        val now = System.currentTimeMillis()
        for (state in snapshot.cardStates) dao.saveState(state, now)
        return ContentImportResult(true, "已恢复教材 ${snapshot.bookId}")
    }

    /** 同步时对端整包内容更新则应用；返回是否真正应用。 */
    fun applyIfNewer(files: Map<String, ByteArray>, manifest: ContentManifest): Boolean {
        if (manifest.schemaVersion != PACK_SCHEMA_VERSION) return false
        if (manifest.scope != "full") return false
        if (validateManifest(manifest, files) != null) return false
        if (!shouldApply(manifest, localManifest())) return false
        applyPack(manifest.files.associateWith { files.getValue(it) }, manifest)
        return true
    }

    /** 打包当前本地内容为整包 zip（用于同步给对端）。 */
    fun exportZip(): ByteArray {
        val local = localManifest()
        val manifest = (if (local != null && local.schemaVersion == PACK_SCHEMA_VERSION) local else assetManifest()) ?: return ByteArray(0)
        val files = manifest.files.associateWith { readBytes(it) }
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(MANIFEST_NAME))
            zip.write(manifest.toJson().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (name in manifest.files) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(files.getValue(name))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun mergeBookPack(
        incoming: ContentManifest,
        incomingEntries: Map<String, ByteArray>,
        local: ContentManifest?
    ): ContentImportResult {
        val localFiles = local?.files?.associateWith { readBytes(it) }?.toMutableMap() ?: mutableMapOf()
        val baseBooks = local?.books?.toMutableMap() ?: mutableMapOf()
        val allBytes = HashMap<String, ByteArray>(localFiles)
        val applied = mutableListOf<String>()

        for (bookId in incoming.bookIds) {
            val entry = incoming.books[bookId] ?: continue
            val old = baseBooks[bookId]
            val newer = old == null ||
                entry.bookVersion > old.bookVersion ||
                (entry.bookVersion == old.bookVersion && entry.contentHash != old.contentHash && entry.contentHash > old.contentHash)
            if (!newer) continue
            if (old == null && entry.files.none { it.endsWith("/meta.json") }) {
                return ContentImportResult(false, "教材 $bookId 缺少基础文件，请先导入完整教材包")
            }
            val oldFiles = old?.files.orEmpty().toSet()
            val incomingFiles = entry.files.toSet()
            val partialUpdate = old != null && oldFiles.containsAll(incomingFiles) && incomingFiles.size < oldFiles.size
            for (name in entry.files) {
                allBytes[name] = incomingEntries.getValue(name)
            }
            if (partialUpdate) {
                val mergedBookFiles = (oldFiles + incomingFiles).sorted()
                val bookBytes = mergedBookFiles.associateWith { allBytes.getValue(it) }
                baseBooks[bookId] = entry.copy(
                    files = mergedBookFiles,
                    contentHash = contentDigest(bookBytes, mergedBookFiles)
                )
            } else {
                baseBooks[bookId] = entry
            }
            applied.add(bookId)
        }
        if (applied.isEmpty()) {
            return ContentImportResult(false, "书目已是相同或更新的版本")
        }

        val mergedFileNames = baseBooks.values.flatMap { it.files }.distinct().sorted()
        val mergedBytes = mergedFileNames.associateWith { allBytes.getValue(it) }
        val mergedVersion = maxOf(local?.contentVersion ?: 0, incoming.contentVersion)
        val merged = ContentManifest(
            schemaVersion = PACK_SCHEMA_VERSION,
            contentVersion = mergedVersion,
            contentHash = contentDigest(mergedBytes, mergedFileNames),
            generatedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            scope = "full",
            bookIds = baseBooks.keys.sorted(),
            books = baseBooks.toSortedMap(),
            files = mergedFileNames
        )
        applyPack(mergedBytes, merged)
        return ContentImportResult(true, "已合并教材 ${applied.joinToString("、")}（版本 $mergedVersion）")
    }

    private fun validateManifest(manifest: ContentManifest, entries: Map<String, ByteArray>): String? {
        if (manifest.schemaVersion != PACK_SCHEMA_VERSION) {
            return "不支持的内容包版本（schemaVersion=${manifest.schemaVersion}）"
        }
        if (manifest.scope != "full" && manifest.scope != "books") {
            return "未知内容包范围：${manifest.scope}"
        }
        if (manifest.files.isEmpty() || manifest.books.isEmpty() || manifest.bookIds.isEmpty()) {
            return "内容包缺少文件清单"
        }
        if (manifest.files.any { entries[it] == null }) {
            return "内容包文件不完整"
        }
        if (manifest.bookIds.toSet() != manifest.books.keys) {
            return "内容包书目信息不一致"
        }
        val expectedFiles = manifest.books.values.flatMap { it.files }.distinct().sorted()
        if (expectedFiles != manifest.files.distinct().sorted()) {
            return "内容包文件归属与文件清单不一致"
        }
        for ((bookId, entry) in manifest.books) {
            if (entry.files.isEmpty() || entry.files.any { entries[it] == null }) {
                return "教材 $bookId 的文件不完整"
            }
            if (contentDigest(entries, entry.files) != entry.contentHash) {
                return "教材 $bookId 校验失败（哈希不一致）"
            }
        }
        if (contentDigest(entries, manifest.files) != manifest.contentHash) {
            return "内容包校验失败（哈希不一致）"
        }
        return null
    }

    private fun seedFromAssets(asset: ContentManifest?) {
        val manifest = asset ?: return
        if (validateManifest(manifest, emptyMap()) == "不支持的内容包版本（schemaVersion=${manifest.schemaVersion}）") return
        if (manifest.schemaVersion != PACK_SCHEMA_VERSION || manifest.files.isEmpty()) return
        val files = manifest.files.associateWith { name ->
            context.assets.open("$ASSET_ROOT/$name").use { it.readBytes() }
        }
        validateManifest(manifest, files)?.let { return }
        applyPack(files, manifest)
    }

    private fun shouldApply(incoming: ContentManifest, local: ContentManifest?): Boolean {
        if (local == null || local.schemaVersion != PACK_SCHEMA_VERSION) return true
        if (incoming.contentVersion != local.contentVersion) {
            return incoming.contentVersion > local.contentVersion
        }
        if (incoming.contentHash == local.contentHash) return false
        return incoming.contentHash > local.contentHash
    }

    private fun applyPack(files: Map<String, ByteArray>, manifest: ContentManifest) {
        val tmp = File(context.filesDir, DIR_NAME + ".tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        for (name in manifest.files) {
            val target = File(tmp, name)
            target.parentFile?.mkdirs()
            target.writeBytes(files.getValue(name))
        }
        File(tmp, MANIFEST_NAME).writeText(manifest.toJson())

        val cardsBytes = manifest.files
            .filter { isBookCardsFile(it) }
            .sorted()
            .map { files.getValue(it) }
        syncCardsFromBytes(cardsBytes)

        dir.deleteRecursively()
        if (!tmp.renameTo(dir)) {
            dir.mkdirs()
            tmp.copyRecursively(dir, overwrite = true)
            tmp.deleteRecursively()
        }

        meta.putAll(metaOf(manifest))
        revision.value = revision.value + 1
    }

    private fun syncCardsFromBytes(cardsBytes: List<ByteArray>) {
        val cards = cardsBytes.flatMap { parseCards(it.toString(Charsets.UTF_8)) }
        FlashcardDao(db).syncCards(cards, System.currentTimeMillis())
    }

    private fun metaOf(manifest: ContentManifest): Map<String, String> = mapOf(
        KEY_VERSION to manifest.contentVersion.toString(),
        KEY_HASH to manifest.contentHash,
        KEY_GENERATED_AT to manifest.generatedAt
    )

    private fun isBookCardsFile(name: String): Boolean =
        name.startsWith("books/") && name.endsWith("/cards.json") && name.count { it == '/' } == 2

    private fun parseCards(text: String): List<Card> {
        val root = JSONObject(text)
        val deckId = root.optString("deck")
        val bookId = root.optString("bookId", "methodology")
        val array = root.optJSONArray("cards") ?: return emptyList()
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
                clozeJson = obj.optJSONArray("cloze")?.toString() ?: "[]",
                importance = obj.optString("importance", ""),
                tagsJson = obj.optJSONArray("tags")?.toString() ?: "[]"
            )
        }
    }

    companion object {
        const val KEY_VERSION = "content_version"
        const val KEY_HASH = "content_hash"
        const val KEY_GENERATED_AT = "content_generated_at"
        const val PACK_SCHEMA_VERSION = 3

        private const val DIR_NAME = "content"
        private const val ASSET_ROOT = "content"
        private const val MANIFEST_NAME = "manifest.json"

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

        fun contentDigest(files: Map<String, ByteArray>, names: List<String>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            for (name in names) {
                digest.update(name.toByteArray(Charsets.UTF_8))
                digest.update(0.toByte())
                files[name]?.let { digest.update(it) }
                digest.update('\n'.code.toByte())
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            return "sha256:$hex"
        }
    }
}
