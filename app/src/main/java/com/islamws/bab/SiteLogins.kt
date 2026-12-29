package com.islamws.bab

import android.content.Context
import org.json.JSONObject

/**
 * A user name and password for a server that asks for one before it hands
 * over a file (HTTP Basic sign-in), the way IDM keeps its site logins.
 *
 * Kept apart from the web passwords and sealed with the same keystore key, so
 * nothing is written in the clear. It is only ever sent to the site it was
 * saved for, and only over https: a plain http address would carry it in the
 * open, so it goes without.
 */
object SiteLogins {

    private const val FILE = "bab_site_logins"

    data class Entry(val host: String, val user: String, val password: String)

    /** The site as it is compared: no www, no port, lower case. */
    fun site(text: String?): String {
        var t = (text ?: "").trim().lowercase()
        t = t.substringAfter("://")
        t = t.substringBefore('/').substringBefore('?').substringBefore('#')
        t = t.substringAfterLast('@')
        return Passwords.site(t)
    }

    /** The header for this address, or null when no login fits it. */
    fun headerFor(url: String, entries: List<Entry>): String? {
        if (!url.trim().lowercase().startsWith("https://")) return null
        val host = site(url)
        if (host.isEmpty()) return null
        val entry = entries.firstOrNull { it.host == host || host.endsWith("." + it.host) } ?: return null
        return basic(entry.user, entry.password)
    }

    fun basic(user: String, password: String): String =
        "Basic " + java.util.Base64.getEncoder().encodeToString((user + ":" + password).toByteArray(Charsets.UTF_8))

    fun headerFor(context: Context, url: String): String? = try {
        headerFor(url, list(context))
    } catch (e: Throwable) {
        null
    }

    fun list(context: Context): List<Entry> {
        val out = ArrayList<Entry>()
        try {
            prefs(context).all.forEach { (_, value) ->
                val text = Passwords.decrypt(value as? String ?: return@forEach) ?: return@forEach
                try {
                    val json = JSONObject(text)
                    out.add(Entry(json.optString("host"), json.optString("user"), json.optString("password")))
                } catch (e: Exception) {
                    // A damaged entry is skipped.
                }
            }
        } catch (e: Throwable) {
            // None readable.
        }
        return out.sortedBy { it.host }
    }

    fun save(context: Context, host: String, user: String, password: String): Boolean {
        return try {
            val clean = site(host)
            if (clean.isEmpty() || user.isEmpty()) return false
            val json = JSONObject().put("host", clean).put("user", user).put("password", password)
            val sealed = Passwords.encrypt(json.toString()) ?: return false
            prefs(context).edit().putString(clean, sealed).apply()
            true
        } catch (e: Throwable) {
            CrashLog.record(context, "saving a site login", e)
            false
        }
    }

    fun delete(context: Context, host: String) {
        try {
            prefs(context).edit().remove(site(host)).apply()
        } catch (e: Throwable) {
            CrashLog.record(context, "deleting a site login", e)
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
