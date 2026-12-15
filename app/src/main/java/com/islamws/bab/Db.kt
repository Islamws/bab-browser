package com.islamws.bab

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Entry(val url: String, val title: String, val time: Long)

data class DownloadRow(
    val dmId: Long,
    val url: String,
    val name: String,
    val mime: String?,
    val size: Long,
    val time: Long
)

/**
 * History, bookmarks, per-site settings and the download list. One small
 * SQLite file, created on first run and never rebuilt.
 */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "bab.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, title TEXT, visited INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_history_visited ON history (visited DESC)")
        db.execSQL("CREATE TABLE bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL UNIQUE, title TEXT, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE sites (host TEXT PRIMARY KEY, desktop INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE downloads (id INTEGER PRIMARY KEY AUTOINCREMENT, dm_id INTEGER NOT NULL, url TEXT, name TEXT, mime TEXT, size INTEGER, created INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Nothing to migrate yet.
    }

    fun addHistory(url: String, title: String) {
        if (url.isEmpty() || url == "about:blank" || url.startsWith("data:")) return
        try {
            val cv = ContentValues()
            cv.put("url", url)
            cv.put("title", title)
            cv.put("visited", System.currentTimeMillis())
            writableDatabase.insert("history", null, cv)
            writableDatabase.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY visited DESC LIMIT 2000)")
        } catch (e: Exception) {
            // History is not worth crashing a page load over.
        }
    }

    fun history(limit: Int = 500): List<Entry> = query(
        "SELECT url, title, visited FROM history GROUP BY url ORDER BY visited DESC LIMIT $limit"
    )

    fun searchHistory(text: String, limit: Int = 200): List<Entry> {
        val q = text.replace("'", "''")
        return query(
            "SELECT url, title, MAX(visited) AS visited FROM history WHERE url LIKE '%$q%' OR title LIKE '%$q%' " +
                "GROUP BY url ORDER BY visited DESC LIMIT $limit"
        )
    }

    private fun query(sql: String): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            readableDatabase.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    out.add(Entry(c.getString(0), c.getString(1) ?: "", c.getLong(2)))
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    fun deleteHistory(url: String) {
        try {
            writableDatabase.delete("history", "url = ?", arrayOf(url))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun clearHistory() {
        try {
            writableDatabase.delete("history", null, null)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun isBookmarked(url: String): Boolean {
        return try {
            readableDatabase.rawQuery("SELECT 1 FROM bookmarks WHERE url = ?", arrayOf(url)).use { it.moveToFirst() }
        } catch (e: Exception) {
            false
        }
    }

    fun addBookmark(url: String, title: String) {
        try {
            val cv = ContentValues()
            cv.put("url", url)
            cv.put("title", title)
            cv.put("created", System.currentTimeMillis())
            writableDatabase.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun removeBookmark(url: String) {
        try {
            writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun bookmarks(): List<Entry> = query("SELECT url, title, created FROM bookmarks ORDER BY created DESC")

    fun setDesktop(host: String, on: Boolean) {
        if (host.isEmpty()) return
        try {
            val cv = ContentValues()
            cv.put("host", host)
            cv.put("desktop", if (on) 1 else 0)
            writableDatabase.insertWithOnConflict("sites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun isDesktop(host: String): Boolean {
        if (host.isEmpty()) return Prefs.desktopDefault
        return try {
            readableDatabase.rawQuery("SELECT desktop FROM sites WHERE host = ?", arrayOf(host)).use { c ->
                if (c.moveToFirst()) c.getInt(0) == 1 else Prefs.desktopDefault
            }
        } catch (e: Exception) {
            Prefs.desktopDefault
        }
    }

    fun addDownload(dmId: Long, url: String, name: String, mime: String?, size: Long) {
        try {
            val cv = ContentValues()
            cv.put("dm_id", dmId)
            cv.put("url", url)
            cv.put("name", name)
            cv.put("mime", mime)
            cv.put("size", size)
            cv.put("created", System.currentTimeMillis())
            writableDatabase.insert("downloads", null, cv)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun downloads(): List<DownloadRow> {
        val out = ArrayList<DownloadRow>()
        try {
            readableDatabase.rawQuery(
                "SELECT dm_id, url, name, mime, size, created FROM downloads ORDER BY created DESC", null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        DownloadRow(
                            c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                            c.getString(3), c.getLong(4), c.getLong(5)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    fun forgetDownload(dmId: Long) {
        try {
            writableDatabase.delete("downloads", "dm_id = ?", arrayOf(dmId.toString()))
        } catch (e: Exception) {
            // ignore
        }
    }

    companion object {
        @Volatile
        private var instance: Db? = null

        fun get(ctx: Context): Db {
            return instance ?: synchronized(this) {
                instance ?: Db(ctx.applicationContext).also { instance = it }
            }
        }
    }
}
