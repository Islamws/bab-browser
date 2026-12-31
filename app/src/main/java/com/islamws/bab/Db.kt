package com.islamws.bab

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class Entry(val url: String, val title: String, val time: Long)

/** A bookmark with the folder it is in; "" is no folder. */
data class Bookmark(val url: String, val title: String, val created: Long, val folder: String)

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
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "bab.db", null, 3) {

    private val app: Context = ctx.applicationContext
    /**
     * The one-time move of old desktop choices off the main thread. The flag is
     * atomic because two pages can ask at the same moment on two threads, and a
     * check-then-set would let both of them run the move.
     */
    private val desktopRekeyed = AtomicBoolean(false)
    private val tidy = Executors.newSingleThreadExecutor { work ->
        Thread(work, "bab-db-tidy").apply { isDaemon = true }
    }


    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, title TEXT, visited INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_history_visited ON history (visited DESC)")
        db.execSQL("CREATE TABLE bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL UNIQUE, title TEXT, created INTEGER NOT NULL, folder TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE sites (host TEXT PRIMARY KEY, desktop INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE downloads (id INTEGER PRIMARY KEY AUTOINCREMENT, dm_id INTEGER NOT NULL, url TEXT, name TEXT, mime TEXT, size INTEGER, created INTEGER NOT NULL)")
        createJobs(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Adding the download manager's own tables leaves everything he already
        // has - history, bookmarks, site settings - exactly as it was.
        createJobs(db)
        // Bookmark folders (version 3): every bookmark he has starts in no folder.
        try {
            db.execSQL("ALTER TABLE bookmarks ADD COLUMN folder TEXT NOT NULL DEFAULT ''")
        } catch (e: Exception) {
            // It is already there.
        }
    }

    private fun createJobs(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS jobs (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, " +
                "name TEXT NOT NULL, mime TEXT, total INTEGER NOT NULL DEFAULT 0, done INTEGER NOT NULL DEFAULT 0, " +
                "status TEXT NOT NULL, error TEXT, target TEXT, created INTEGER NOT NULL, updated INTEGER NOT NULL, " +
                "referer TEXT, agent TEXT, cookie TEXT, sent_url TEXT, status_code INTEGER, body_snippet TEXT, req_headers TEXT, page_agent TEXT, mint TEXT, remux TEXT, priority INTEGER, category TEXT, wifi_only INTEGER, sha256 TEXT)"
        )
        // A database made before these columns existed gets them added here.
        listOf(
            "referer" to "TEXT",
            "agent" to "TEXT",
            "cookie" to "TEXT",
            "sent_url" to "TEXT",
            "status_code" to "INTEGER",
            "body_snippet" to "TEXT",
            "req_headers" to "TEXT",
            "page_agent" to "TEXT",
            "mint" to "TEXT",
            "remux" to "TEXT",
            "priority" to "INTEGER",
            "category" to "TEXT",
            "wifi_only" to "INTEGER",
            "sha256" to "TEXT"
        ).forEach { (name, type) ->
            try {
                db.execSQL("ALTER TABLE jobs ADD COLUMN " + name + " " + type)
            } catch (e: Exception) {
                // It is already there.
            }
        }
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS parts (job_id INTEGER NOT NULL, idx INTEGER NOT NULL, " +
                "start INTEGER NOT NULL, end INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY (job_id, idx))"
        )
    }

    private var visitsSinceTrim = 0

        fun addHistory(url: String, title: String) {
        if (url.isEmpty() || url == "about:blank" || url.startsWith("data:")) return
        try {
            val cv = ContentValues()
            cv.put("url", url)
            cv.put("title", title)
            cv.put("visited", System.currentTimeMillis())
            val db = writableDatabase
            db.insert("history", null, cv)
            // Kept far longer than before now that history loads a page at a
            // time; trimmed once in a while rather than on every visit.
            if (++visitsSinceTrim >= 50) {
                visitsSinceTrim = 0
                db.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY visited DESC LIMIT $HISTORY_KEPT)")
            }
        } catch (e: Exception) {
            // History is not worth crashing a page load over.
        }
    }

    /** History, newest first, a page at a time: offset rows are skipped. */
    fun history(limit: Int = 500, offset: Int = 0): List<Entry> = query(
        "SELECT url, title, MAX(visited) AS visited FROM history GROUP BY url ORDER BY visited DESC " +
            "LIMIT ${limit.coerceAtLeast(1)} OFFSET ${offset.coerceAtLeast(0)}"
    )

    fun searchHistory(text: String, limit: Int = 200, offset: Int = 0): List<Entry> {
        val like = "%" + text + "%"
        return query(
            "SELECT url, title, MAX(visited) AS visited FROM history WHERE url LIKE ? OR title LIKE ? " +
                "GROUP BY url ORDER BY visited DESC LIMIT ${limit.coerceAtLeast(1)} OFFSET ${offset.coerceAtLeast(0)}",
            arrayOf(like, like)
        )
    }

    /** How many different pages the search finds, as the history list shows them. */
    fun countHistory(text: String = ""): Int = try {
        val like = "%" + text + "%"
        val sql = if (text.isEmpty()) "SELECT COUNT(DISTINCT url) FROM history"
        else "SELECT COUNT(DISTINCT url) FROM history WHERE url LIKE ? OR title LIKE ?"
        readableDatabase.rawQuery(sql, if (text.isEmpty()) null else arrayOf(like, like)).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    } catch (e: Exception) {
        0
    }

    /** Removes only what the search finds, every visit of it; the rest of history stays. */
    fun deleteHistoryMatching(text: String): Int = try {
        if (text.isEmpty()) 0 else {
            val like = "%" + text + "%"
            writableDatabase.delete("history", "url LIKE ? OR title LIKE ?", arrayOf(like, like))
        }
    } catch (e: Exception) {
        0
    }

    private fun query(sql: String, args: Array<String>? = null): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            readableDatabase.rawQuery(sql, args).use { c ->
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

    /**
     * Saves a bookmark, or brings one he has back to the top with the new
     * title. The folder it is in stays unless one is given.
     */
    fun addBookmark(url: String, title: String, folder: String? = null) {
        try {
            val db = writableDatabase
            val cv = ContentValues()
            cv.put("title", title)
            cv.put("created", System.currentTimeMillis())
            if (folder != null) cv.put("folder", folder.trim())
            if (db.update("bookmarks", cv, "url = ?", arrayOf(url)) == 0) {
                cv.put("url", url)
                db.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    /** Bookmarks newest first; with a folder, only that folder's. */
    fun bookmarksIn(folder: String? = null): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        try {
            val sql = "SELECT url, title, created, folder FROM bookmarks" +
                (if (folder == null) "" else " WHERE folder = ?") + " ORDER BY created DESC"
            readableDatabase.rawQuery(sql, if (folder == null) null else arrayOf(folder)).use { c ->
                while (c.moveToNext()) {
                    out.add(Bookmark(c.getString(0), c.getString(1) ?: "", c.getLong(2), c.getString(3) ?: ""))
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    /** The folders that hold at least one bookmark, by name. */
    fun bookmarkFolders(): List<String> {
        val out = ArrayList<String>()
        try {
            readableDatabase.rawQuery(
                "SELECT DISTINCT folder FROM bookmarks WHERE folder != '' ORDER BY folder COLLATE NOCASE", null
            ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    fun renameBookmark(url: String, title: String) {
        try {
            val cv = ContentValues()
            cv.put("title", title)
            writableDatabase.update("bookmarks", cv, "url = ?", arrayOf(url))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun setBookmarkFolder(url: String, folder: String) {
        try {
            val cv = ContentValues()
            cv.put("folder", folder.trim())
            writableDatabase.update("bookmarks", cv, "url = ?", arrayOf(url))
        } catch (e: Exception) {
            // ignore
        }
    }

    /** Renames a folder; "" as the new name takes its bookmarks out of any folder. */
    fun renameBookmarkFolder(from: String, to: String) {
        try {
            val cv = ContentValues()
            cv.put("folder", to.trim())
            writableDatabase.update("bookmarks", cv, "folder = ?", arrayOf(from))
        } catch (e: Exception) {
            // ignore
        }
    }

    /**
     * The bookmarks he opens most, by how many times history has them; the
     * newest ones fill in when history has too few.
     */
    fun mostOpenedBookmarks(limit: Int = 8): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        try {
            readableDatabase.rawQuery(
                "SELECT b.url, b.title, b.created, b.folder, COUNT(h.id) AS n FROM bookmarks b " +
                    "JOIN history h ON h.url = b.url GROUP BY b.url ORDER BY n DESC, b.created DESC LIMIT $limit",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(Bookmark(c.getString(0), c.getString(1) ?: "", c.getLong(2), c.getString(3) ?: ""))
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        if (out.size < limit) {
            val have = out.mapTo(HashSet()) { it.url }
            out.addAll(bookmarksIn().filter { have.add(it.url) }.take(limit - out.size))
        }
        return out
    }

    fun removeBookmark(url: String) {
        try {
            writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun bookmarks(): List<Entry> = query("SELECT url, title, created FROM bookmarks ORDER BY created DESC")

    /** How many bookmarks he has, for the line in Settings. */
    fun bookmarkCount(): Int = count("bookmarks")

    /** How many pages are in the history, for the line in Settings. */
    fun historyCount(): Int = count("history")

    private fun count(table: String): Int = try {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM " + table, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    } catch (e: Throwable) {
        0
    }

    /** His desktop choice, kept for the whole site (see DesktopSite). */
    fun setDesktop(host: String, on: Boolean) {
        if (host.isEmpty()) return
        rekeyDesktopSites()
        try {
            val cv = ContentValues()
            cv.put("host", DesktopSite.key(host))
            cv.put("desktop", if (on) 1 else 0)
            writableDatabase.insertWithOnConflict("sites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun isDesktop(host: String): Boolean {
        if (host.isEmpty()) return Prefs.desktopDefault
        rekeyDesktopSites()
        return try {
            // The site's own key first, then the exact hosts a choice kept
            // before the move might still sit under, so nothing he already chose
            // is lost while the move is happening - or if it never happens.
            val where = DesktopSite.lookups(host) + DesktopSite.legacy(host)
            val marks = "?" + ",?".repeat(where.size - 1)
            val found = HashMap<String, Int>(where.size)
            readableDatabase.rawQuery(
                "SELECT host, desktop FROM sites WHERE host IN (" + marks + ")",
                where.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) found[c.getString(0)] = c.getInt(1)
            }
            for (site in where) found[site]?.let { return it == 1 }
            Prefs.desktopDefault
        } catch (e: Exception) {
            Prefs.desktopDefault
        }
    }

    /**
     * Choices kept before were kept for the exact host, m.youtube.com and the
     * like. Once per launch they are moved to the site's own key, so the one he
     * already made keeps working instead of bouncing.
     */
    private fun rekeyDesktopSites() {
        // Whatever asks first only starts the move; nothing waits on it, so a
        // page never stalls while the table is rewritten.
        if (!desktopRekeyed.compareAndSet(false, true)) return
        try {
            tidy.execute { rekeyNow() }
        } catch (e: Throwable) {
            desktopRekeyed.set(false)
        }
    }

    private fun rekeyNow() {
        try {
            val rows = ArrayList<Pair<String, Int>>()
            readableDatabase.rawQuery("SELECT host, desktop FROM sites", null).use { c ->
                while (c.moveToNext()) rows.add(c.getString(0) to c.getInt(1))
            }
            val db = writableDatabase
            for ((host, desktop) in rows) {
                val key = DesktopSite.key(host)
                if (key == host) continue
                // A choice already kept for the site wins over an old one for a host.
                if (rows.none { it.first == key }) {
                    val cv = ContentValues()
                    cv.put("host", key)
                    cv.put("desktop", desktop)
                    db.insertWithOnConflict("sites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
                db.delete("sites", "host = ?", arrayOf(host))
            }
        } catch (e: Exception) {
            // Left as it was; the next launch tries again.
            desktopRekeyed.set(false)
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

    /**
     * Addresses to offer while he types: what he visited and what he saved,
     * newest first, one line per address.
     */
    fun suggest(query: String, limit: Int): List<Entry> {
        val out = ArrayList<Entry>()
        val trimmed = query.trim()
        if (trimmed.length < 2) return out
        val like = "%" + trimmed + "%"
        try {
            readableDatabase.rawQuery(
                "SELECT url, title, MAX(seen) AS last FROM (" +
                    "SELECT url, title, visited AS seen FROM history WHERE url LIKE ? OR title LIKE ? " +
                    "UNION ALL " +
                    "SELECT url, title, created AS seen FROM bookmarks WHERE url LIKE ? OR title LIKE ?" +
                    ") GROUP BY url ORDER BY last DESC LIMIT ?",
                arrayOf(like, like, like, like, limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(Entry(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2)))
                }
            }
        } catch (e: Exception) {
            // A suggestion is never worth an error on screen.
        }
        return out
    }

    // ------------------------------------------------------- download manager

    fun addJob(
        url: String,
        name: String,
        mime: String?,
        total: Long,
        referer: String? = null,
        agent: String? = null,
        cookie: String? = null,
        pageAgent: String? = null,
        remux: String? = null,
        category: String? = null,
        wifiOnly: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        ensureJobTables()
        // Asking for a file that failed a minute ago is a retry, not a new
        // download: the row is reused so his list does not fill with the same
        // episode fourteen times.
        val previous = jobs().firstOrNull { it.url == url && it.status == Jobs.FAILED }
        if (previous != null) {
            val again = ContentValues()
            again.put("name", name)
            again.put("mime", mime)
            again.put("referer", referer)
            again.put("agent", agent)
            again.put("page_agent", pageAgent)
            again.put("remux", remux)
            again.put("cookie", cookie)
            again.put("category", Folders.valid(category))
            again.put("wifi_only", if (wifiOnly) 1 else 0)
            again.put("sha256", null as String?)
            again.put("total", total)
            again.put("done", 0)
            again.put("status", Jobs.QUEUED)
            again.put("error", null as String?)
            again.put("target", null as String?)
            again.put("sent_url", null as String?)
            again.put("status_code", 0)
            again.put("body_snippet", null as String?)
            again.put("req_headers", null as String?)
            again.put("updated", now)
            writableDatabase.update("jobs", again, "id = ?", arrayOf(previous.id.toString()))
            saveParts(previous.id, emptyList())
            return previous.id
        }
        val cv = ContentValues()
        cv.put("url", url)
        cv.put("name", name)
        cv.put("mime", mime)
        cv.put("referer", referer)
        cv.put("agent", agent)
        cv.put("cookie", cookie)
        cv.put("page_agent", pageAgent)
        cv.put("remux", remux)
        cv.put("category", Folders.valid(category))
        cv.put("wifi_only", if (wifiOnly) 1 else 0)
        cv.put("total", total)
        cv.put("done", 0)
        cv.put("status", Jobs.QUEUED)
        cv.put("created", now)
        cv.put("updated", now)
        return writableDatabase.insertOrThrow("jobs", null, cv)
    }

    /**
     * A download must never fail because a table is missing: this makes sure
     * the two tables exist before anything is written to them.
     */
    fun ensureJobTables() {
        try {
            createJobs(writableDatabase)
        } catch (e: Exception) {
            // The insert that follows will report the real problem.
        }
    }

    fun jobs(): List<Job> {
        val out = ArrayList<Job>()
        try {
            readableDatabase.rawQuery(
                "SELECT id, url, name, mime, total, done, status, error, target, created, " +
                    "referer, agent, cookie, sent_url, status_code, body_snippet, req_headers, page_agent, mint, remux, " +
                    "updated, priority, category, wifi_only, sha256 FROM jobs " +
                    "ORDER BY CASE status WHEN 'running' THEN 0 WHEN 'queued' THEN 1 WHEN 'paused' THEN 2 ELSE 3 END, created DESC",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        Job(
                            c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                            c.getString(3), c.getLong(4), c.getLong(5), c.getString(6) ?: Jobs.QUEUED,
                            c.getString(7), c.getString(8), c.getLong(9),
                            c.getString(10), c.getString(11), c.getString(12),
                            c.getString(13), c.getInt(14), c.getString(15), c.getString(16), c.getString(17), c.getString(18),
                            c.getString(19), c.getLong(20),
                            c.getLong(21), c.getString(22), c.getInt(23) != 0, c.getString(24)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    fun job(id: Long): Job? = jobs().firstOrNull { it.id == id }

    /**
     * A job still marked running means the process died in the middle of it.
     * It goes back to the queue so it carries on from the part offsets saved
     * on disk, instead of sitting there looking busy for ever.
     */
    fun recoverRunning(): Int {
        return try {
            val cv = ContentValues()
            cv.put("status", Jobs.QUEUED)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "status = ?", arrayOf(Jobs.RUNNING))
        } catch (e: Exception) {
            0
        }
    }

    /**
     * A job marked running that has not moved for a while belongs to a process
     * that is gone. It goes back in the queue instead of holding the slot for
     * ever. A job that is really running writes its progress every second, so
     * its updated time is always fresh.
     */
    /** What Bab actually put on the wire, and what came back, for the row. */
    fun setJobRequest(id: Long, sentUrl: String?, status: Int, snippet: String?, headers: String? = null) {
        try {
            val cv = ContentValues()
            if (sentUrl != null) cv.put("sent_url", sentUrl)
            if (status > 0) cv.put("status_code", status)
            if (snippet != null) cv.put("body_snippet", snippet.take(600))
            if (headers != null) cv.put("req_headers", headers)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The row is still worth showing without it.
        }
    }

    fun resetStaleRunning(olderThanMillis: Long): Int {
        return try {
            val cutoff = System.currentTimeMillis() - olderThanMillis
            val cv = ContentValues()
            cv.put("status", Jobs.QUEUED)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "status = ? AND updated < ?", arrayOf(Jobs.RUNNING, cutoff.toString()))
        } catch (e: Exception) {
            0
        }
    }

    fun hasQueued(): Boolean = try {
        readableDatabase.rawQuery("SELECT 1 FROM jobs WHERE status = ? LIMIT 1", arrayOf(Jobs.QUEUED))
            .use { it.moveToFirst() }
    } catch (e: Exception) {
        false
    }

    fun nextQueued(onWifi: Boolean = true): Job? = DownloadQueue.next(jobs(), onWifi)

    /** "Download this first": ahead of every other queued file. */
    fun setJobPriorityFirst(id: Long) {
        try {
            val top = jobs().maxOfOrNull { it.priority } ?: 0L
            val cv = ContentValues()
            cv.put("priority", top + 1)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The queue keeps its old order.
        }
    }

    /** The finished file's SHA-256, for its details. */
    fun setJobSha256(id: Long, sha256: String?) {
        try {
            val cv = ContentValues()
            cv.put("sha256", sha256)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The details sheet can work it out again on demand.
        }
    }

    /** The name and type a finished job is saved under. */
    fun setJobNameMime(id: Long, name: String, mime: String?) {
        try {
            val cv = ContentValues()
            cv.put("name", name)
            cv.put("mime", mime)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The name it had still stands.
        }
    }

    /** The cookies the job's session really has, page and mint together. */
    fun setJobCookie(id: Long, cookie: String?) {
        try {
            val cv = ContentValues()
            cv.put("cookie", cookie)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The old cookies still stand.
        }
    }

    /** How the address in use was minted, in words, for the card. */
    fun setJobMint(id: Long, note: String) {
        try {
            val cv = ContentValues()
            cv.put("mint", note)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The card simply says nothing about it.
        }
    }

    /** The name the page itself was loaded with, which the address is bound to. */
    fun setJobAgent(id: Long, agent: String) {
        try {
            val cv = ContentValues()
            cv.put("agent", agent)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The old name still stands.
        }
    }

    /** A fresh address from the page, and the size that goes with it. */
    fun setJobUrl(id: Long, url: String, total: Long) {
        val cv = ContentValues()
        cv.put("url", url)
        cv.put("total", total)
        cv.put("sent_url", url as String?)
        cv.put("status_code", 0)
        cv.put("req_headers", null as String?)
        cv.put("body_snippet", null as String?)
        try {
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // The old address still stands.
        }
    }

    fun setJobStatus(id: Long, status: String, error: String? = null) {
        try {
            val cv = ContentValues()
            cv.put("status", status)
            cv.put("error", error)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
            JobTimes.mark(app, id, status)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun setJobProgress(id: Long, done: Long, total: Long) {
        try {
            val cv = ContentValues()
            cv.put("done", done)
            if (total > 0) cv.put("total", total)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // ignore
        }
    }

    /** Every running job goes to paused, and stays where it got to. */
    fun pauseAll(): Int = try {
        val cv = ContentValues()
        cv.put("status", Jobs.PAUSED)
        cv.put("updated", System.currentTimeMillis())
        writableDatabase.update("jobs", cv, "status = ?", arrayOf(Jobs.RUNNING))
    } catch (e: Exception) {
        0
    }

    /** Everything paused goes back in the queue. */
    fun requeuePaused(): Int = try {
        val cv = ContentValues()
        cv.put("status", Jobs.QUEUED)
        cv.put("updated", System.currentTimeMillis())
        writableDatabase.update("jobs", cv, "status = ?", arrayOf(Jobs.PAUSED))
    } catch (e: Exception) {
        0
    }

    fun setJobName(id: Long, name: String) {
        try {
            val cv = ContentValues()
            cv.put("name", name)
            cv.put("updated", System.currentTimeMillis())
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun setJobTarget(id: Long, target: String?) {
        try {
            val cv = ContentValues()
            cv.put("target", target)
            writableDatabase.update("jobs", cv, "id = ?", arrayOf(id.toString()))
        } catch (e: Exception) {
            // ignore
        }
    }

    fun deleteJob(id: Long) {
        try {
            writableDatabase.delete("jobs", "id = ?", arrayOf(id.toString()))
            writableDatabase.delete("parts", "job_id = ?", arrayOf(id.toString()))
            JobTimes.forget(app, id)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun saveParts(jobId: Long, parts: List<Part>) {
        try {
            writableDatabase.beginTransaction()
            writableDatabase.delete("parts", "job_id = ?", arrayOf(jobId.toString()))
            parts.forEach { part ->
                val cv = ContentValues()
                cv.put("job_id", jobId)
                cv.put("idx", part.idx)
                cv.put("start", part.start)
                cv.put("end", part.end)
                cv.put("done", part.done)
                writableDatabase.insert("parts", null, cv)
            }
            writableDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            // ignore
        } finally {
            try {
                writableDatabase.endTransaction()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    fun parts(jobId: Long): List<Part> {
        val out = ArrayList<Part>()
        try {
            readableDatabase.rawQuery(
                "SELECT idx, start, end, done FROM parts WHERE job_id = ? ORDER BY idx", arrayOf(jobId.toString())
            ).use { c ->
                while (c.moveToNext()) out.add(Part(c.getInt(0), c.getLong(1), c.getLong(2), c.getLong(3)))
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    companion object {
        /** Visits kept in history (was 2000); older ones go. */
        const val HISTORY_KEPT = 20000

        @Volatile
        private var instance: Db? = null

        fun get(ctx: Context): Db {
            return instance ?: synchronized(this) {
                instance ?: Db(ctx.applicationContext).also { instance = it }
            }
        }
    }
}
