package com.islamws.bab

import android.content.Context
import android.content.SharedPreferences

/**
 * What each site was let use: the camera, the microphone, his location. A
 * site that asks and is given it is written down here, so Settings can show
 * the list and take any of it back. One he blocks is refused from then on
 * without a question; everything else works as it always has.
 */
object SitePerms {

    const val CAMERA = "camera"
    const val MIC = "mic"
    const val LOCATION = "location"

    const val ALLOWED = "allow"
    const val BLOCKED = "block"

    private const val FILE = "bab_site_perms"
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    private fun key(host: String, what: String) = DesktopSite.key(host) + "|" + what

    fun state(host: String, what: String): String? =
        if (host.isBlank()) null else sp?.getString(key(host, what), null)

    fun isBlocked(host: String, what: String): Boolean = state(host, what) == BLOCKED

    fun set(host: String, what: String, value: String?) {
        if (host.isBlank()) return
        val e = sp?.edit() ?: return
        if (value == null) e.remove(key(host, what)) else e.putString(key(host, what), value)
        e.apply()
    }

    /** Records what a site was just given. A block he set stays a block. */
    fun noteAllowed(host: String, what: String) {
        if (!isBlocked(host, what)) set(host, what, ALLOWED)
    }

    /** Every site with anything recorded, and what. */
    fun all(): Map<String, Map<String, String>> {
        val out = LinkedHashMap<String, MutableMap<String, String>>()
        sp?.all?.forEach { (k, v) ->
            val at = k.lastIndexOf('|')
            if (at <= 0 || v !is String) return@forEach
            out.getOrPut(k.substring(0, at)) { LinkedHashMap() }[k.substring(at + 1)] = v
        }
        return out.toSortedMap()
    }

    fun forget(site: String) {
        val e = sp?.edit() ?: return
        listOf(CAMERA, MIC, LOCATION).forEach { e.remove("$site|$it") }
        e.apply()
    }

    fun label(what: String): String = when (what) {
        CAMERA -> "Camera"
        MIC -> "Microphone"
        LOCATION -> "Location"
        else -> what
    }
}
