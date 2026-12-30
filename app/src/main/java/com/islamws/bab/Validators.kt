package com.islamws.bab

import android.content.Context

/**
 * What the server said the file is (its ETag and Last-Modified), kept per
 * download, so a download carried on later can tell the file did not change
 * in between. Otherwise half of one file and half of another make a broken
 * one that looks fine.
 */
object Validators {

    private const val FILE = "bab_validators"

    data class Seen(val etag: String?, val modified: String?) {
        val empty: Boolean get() = etag.isNullOrBlank() && modified.isNullOrBlank()
    }

    /** What If-Range carries: a strong ETag first (a weak one may not be used), else the date. */
    fun ifRange(seen: Seen?): String? {
        if (seen == null) return null
        val tag = seen.etag?.trim()
        if (!tag.isNullOrEmpty() && !tag.startsWith("W/")) return tag
        return seen.modified?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Whether the file changed: the ETags differ when both were given, or, with
     * no ETags to go by, the dates differ. Nothing to compare is no change.
     */
    fun changed(before: Seen?, now: Seen): Boolean {
        if (before == null || before.empty || now.empty) return false
        val a = before.etag?.trim()?.removePrefix("W/")
        val b = now.etag?.trim()?.removePrefix("W/")
        if (!a.isNullOrEmpty() && !b.isNullOrEmpty()) return a != b
        val x = before.modified?.trim()
        val y = now.modified?.trim()
        if (!x.isNullOrEmpty() && !y.isNullOrEmpty()) return x != y
        return false
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(context: Context, id: Long): Seen? = try {
        val p = prefs(context)
        Seen(p.getString("e$id", null), p.getString("m$id", null)).takeIf { !it.empty }
    } catch (e: Throwable) {
        null
    }

    fun save(context: Context, id: Long, seen: Seen) {
        if (seen.empty) return
        try {
            prefs(context).edit().putString("e$id", seen.etag).putString("m$id", seen.modified).apply()
        } catch (e: Throwable) {
            // Only a check is lost.
        }
    }

    fun clear(context: Context, id: Long) {
        try {
            prefs(context).edit().remove("e$id").remove("m$id").apply()
        } catch (e: Throwable) {
            // Nothing to clear.
        }
    }
}
