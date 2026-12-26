package com.islamws.bab

import org.json.JSONArray
import org.json.JSONObject

/**
 * His bookmarks and history as one readable file, so they are not trapped on
 * one phone. The file is plain JSON on purpose: another browser or a script can
 * read it, and it can be imported again on any phone.
 *
 * Importing also takes the bookmark file Chrome and Firefox export (see
 * BookmarkImport), because the day he moves to Bab is the day that file
 * matters most. Either way only http and https addresses are taken: a backup
 * file is something he may be handed, and a javascript: or file: address
 * saved as a bookmark is a trap, not a bookmark.
 */
object Backup {

    private const val APP = "bab"
    private const val VERSION = 1

    fun export(db: Db, historyLimit: Int = 5000): String {
        val bookmarks = JSONArray()
        db.bookmarksIn().forEach { entry ->
            val item = JSONObject()
                .put("url", entry.url)
                .put("title", entry.title)
                .put("created", entry.created)
            if (entry.folder.isNotEmpty()) item.put("folder", entry.folder)
            bookmarks.put(item)
        }
        val history = JSONArray()
        db.history(historyLimit).forEach { entry ->
            history.put(
                JSONObject()
                    .put("url", entry.url)
                    .put("title", entry.title)
                    .put("visited", entry.time)
            )
        }
        return JSONObject()
            .put("app", APP)
            .put("version", VERSION)
            .put("exported", System.currentTimeMillis())
            .put("bookmarks", bookmarks)
            .put("history", history)
            .toString(2)
            // JSON allows a slash to be escaped; a file he might read or open in
            // an editor should keep plain addresses.
            .replace("\\/", "/")
    }

    /** Returns how many bookmarks and how many history entries were added. */
    fun import(db: Db, text: String): Pair<Int, Int> {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) {
            // Not Bab's JSON: a Chrome or Firefox bookmark file, or nothing
            // Bab should touch. An empty result is refused out loud, so a
            // wrong file never looks like a successful import of nothing.
            val bookmarks = BookmarkImport.parse(text)
            if (bookmarks.isEmpty()) {
                throw IllegalArgumentException("not a Bab backup or a bookmark file")
            }
            bookmarks.forEach { entry -> db.addBookmark(entry.url, entry.title) }
            return bookmarks.size to 0
        }
        val root = JSONObject(text)
        var bookmarkCount = 0
        var historyCount = 0
        val bookmarks = root.optJSONArray("bookmarks") ?: JSONArray()
        for (index in 0 until bookmarks.length()) {
            val entry = bookmarks.optJSONObject(index) ?: continue
            val url = entry.optString("url")
            if (!isWebAddress(url)) continue
            db.addBookmark(url, entry.optString("title"), entry.optString("folder").takeIf { it.isNotBlank() })
            bookmarkCount++
        }
        val history = root.optJSONArray("history") ?: JSONArray()
        for (index in 0 until history.length()) {
            val entry = history.optJSONObject(index) ?: continue
            val url = entry.optString("url")
            if (!isWebAddress(url)) continue
            db.addHistory(url, entry.optString("title"))
            historyCount++
        }
        return bookmarkCount to historyCount
    }

    private fun isWebAddress(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun fileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US)
            .format(java.util.Date())
        return "bab-backup-" + stamp + ".json"
    }
}
