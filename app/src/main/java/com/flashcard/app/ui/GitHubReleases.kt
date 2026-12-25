package com.flashcard.app.ui

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/** GitHub 仓库信息与 Release 更新日志拉取 */
object GitHubRepo {
    const val OWNER = "kidnappe"
    const val NAME = "flashbook"
    const val URL = "https://github.com/$OWNER/$NAME"
    const val ISSUES_URL = "$URL/issues"
    private const val RELEASES_API = "https://api.github.com/repos/$OWNER/$NAME/releases?per_page=30"
    const val RELEASES_PAGE_URL = "$URL/releases"

    fun fetchReleases(): List<ChangelogRelease>? {
        val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "FlashBook-Android")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseGitHubReleases(body)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}

private fun parseGitHubReleases(json: String): List<ChangelogRelease> {
    val arr = JSONArray(json)
    val list = ArrayList<ChangelogRelease>()
    for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        if (obj.optBoolean("draft", false)) continue
        val tag = obj.optString("tag_name").trim()
        val name = obj.optString("name").trim()
        val version = tag.removePrefix("v").removePrefix("V").ifBlank { name.removePrefix("v") }
        if (version.isBlank()) continue
        val date = obj.optString("published_at").take(10)
        val title = name.removePrefix("v$version").trim().trim('-', '·', ':', '：').ifBlank { "版本更新" }
        list.add(
            ChangelogRelease(
                version = version,
                date = date,
                title = title,
                sections = parseReleaseBody(obj.optString("body").trim())
            )
        )
    }
    return list.sortedWith { a, b ->
        val va = versionParts(a.version)
        val vb = versionParts(b.version)
        val len = maxOf(va.size, vb.size)
        var cmp = 0
        for (i in 0 until len) {
            cmp = vb.getOrElse(i) { 0 }.compareTo(va.getOrElse(i) { 0 })
            if (cmp != 0) break
        }
        if (cmp != 0) cmp else b.date.compareTo(a.date)
    }
}

private fun versionParts(version: String): List<Int> = version
    .trim()
    .removePrefix("v")
    .removePrefix("V")
    .split('.', '-', ' ')
    .mapNotNull { it.toIntOrNull() }

private fun parseReleaseBody(body: String): List<ChangelogSection> {
    if (body.isBlank()) {
        return listOf(ChangelogSection("更新内容", listOf("本次更新内容详见 GitHub Release。")))
    }
    val sections = ArrayList<ChangelogSection>()
    var currentTitle = "更新内容"
    val currentItems = ArrayList<String>()
    fun flush() {
        if (currentItems.isNotEmpty()) {
            sections.add(ChangelogSection(currentTitle, currentItems.toList()))
            currentItems.clear()
        }
    }
    fun clean(raw: String): String = raw
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("`(.+?)`"), "$1")
        .replace(Regex("\\[(.+?)]\\(.+?\\)"), "$1")
        .trim()
    for (raw in body.lines()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith("#")) {
            val heading = clean(line.trimStart('#').trim())
            if (heading.isNotEmpty()) {
                flush()
                currentTitle = heading
            }
        } else if (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ")) {
            val item = clean(line.drop(2))
            if (item.isNotEmpty()) currentItems.add(item)
        } else {
            val item = clean(line)
            if (item.isNotEmpty()) currentItems.add(item)
        }
    }
    flush()
    return sections.ifEmpty { listOf(ChangelogSection("更新内容", listOf(clean(body)))) }
}
