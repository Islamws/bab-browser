package com.islamws.bab

import android.content.Context
import android.content.SharedPreferences

/**
 * A text size for one site, over the size every page opens at. Kept by site
 * (m.example.com and www.example.com are one), and forgotten by choosing the
 * usual size again.
 */
object SiteText {
    private const val FILE = "bab_site_text"
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    /** The size this site's pages open at: its own, or the usual one. */
    fun zoomFor(host: String): Int {
        if (host.isBlank()) return Prefs.textZoom
        return own(host) ?: Prefs.textZoom
    }

    fun own(host: String): Int? {
        val key = DesktopSite.key(host)
        if (key.isEmpty()) return null
        val v = sp?.getInt(key, 0) ?: 0
        return if (v in QuickPanel.TEXT_MIN..QuickPanel.TEXT_MAX) v else null
    }

    fun set(host: String, percent: Int?) {
        val key = DesktopSite.key(host)
        if (key.isEmpty()) return
        val e = sp?.edit() ?: return
        if (percent == null || percent == Prefs.textZoom) e.remove(key) else e.putInt(key, percent.coerceIn(QuickPanel.TEXT_MIN, QuickPanel.TEXT_MAX))
        e.apply()
    }

    fun all(): Map<String, Int> =
        sp?.all?.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }?.toMap() ?: emptyMap()
}
