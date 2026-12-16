package com.islamws.bab

import org.json.JSONArray
import org.json.JSONObject

/**
 * His bookmarks and history as one readable file, so they are not trapped on
 * one phone. The file is plain JSON on purpose: another browser or a script can
 * read it, and it can be imported again on any phone.
 */
object Backup {

    private const val APP = "bab"
    private const val VERSION = 1

    fun export(db: Db, historyLimit: Int = 5000): String {
        val bookmarks = JSONArray()
        db.bookmarks().forEach { entry ->
            bookmarks.put(
                JSONObject()
                    .put("url", entry.url)
                    .put("title", entry.title)
                    .put("created", entry.time)
            )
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
        val root = JSONObject(text)
        var bookmarkCount = 0
        var historyCount = 0
        val bookmarks = root.optJSONArray("bookmarks") ?: JSONArray()
        for (index in 0 until bookmarks.length()) {
            val entry = bookmarks.optJSONObject(index) ?: continue
            val url = entry.optString("url")
            if (url.isEmpty()) continue
            db.addBookmark(url, entry.optString("title"))
            bookmarkCount++
        }
        val history = root.optJSONArray("history") ?: JSONArray()
        for (index in 0 until history.length()) {
            val entry = history.optJSONObject(index) ?: continue
            val url = entry.optString("url")
            if (url.isEmpty()) continue
            db.addHistory(url, entry.optString("title"))
            historyCount++
        }
        return bookmarkCount to historyCount
    }

    fun fileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US)
            .format(java.util.Date())
        return "bab-backup-" + stamp + ".json"
    }
}
