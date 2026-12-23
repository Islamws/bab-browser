package com.islamws.bab

import android.content.Context
import android.content.SharedPreferences

/**
 * Spaces: tabs kept in named groups ("Work", "Films", "Study"), each with its
 * own colour. Main is always there and cannot be removed, so with no other
 * space made Bab behaves exactly as it did: every tab is in Main.
 *
 * A space can keep its own sign-ins: its tabs then run in a WebView profile of
 * their own, with cookies and storage apart from every other space. That needs
 * a WebView new enough to have profiles; on an older one the choice is not
 * offered.
 */
object Spaces {

    const val MAIN = ""
    const val MAIN_NAME = "Main"

    /** The colours a space can have, picked in order for each new one. */
    val COLOURS = intArrayOf(
        0xFF7C6CFF.toInt(), 0xFF2EC4B6.toInt(), 0xFFFF9F1C.toInt(),
        0xFFFF5C8A.toInt(), 0xFF4EA8DE.toInt(), 0xFF8AC926.toInt()
    )

    data class Space(val id: String, val name: String, val colour: Int, val isolated: Boolean = false) {
        val isMain: Boolean get() = id == MAIN
        /** The WebView profile its tabs use, or null for the shared one. */
        val profile: String? get() = if (isolated && !isMain) "space_$id" else null
    }

    private const val FILE = "bab_spaces"
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    val main = Space(MAIN, MAIN_NAME, 0xFF9AA0AC.toInt())

    /** Every space, Main first. */
    fun all(): List<Space> = listOf(main) + parse(sp?.getString("list", "") ?: "")

    fun find(id: String?): Space = all().firstOrNull { it.id == (id ?: MAIN) } ?: main

    var current: String
        get() = sp?.getString("current", MAIN)?.takeIf { id -> all().any { it.id == id } } ?: MAIN
        set(value) { sp?.edit()?.putString("current", value)?.apply() }

    /** Which space each remembered tab was in, as "space<TAB>address" lines. */
    var lastTabs: String
        get() = sp?.getString("last_tabs", "") ?: ""
        set(value) { sp?.edit()?.putString("last_tabs", value)?.apply() }

    fun add(name: String, isolated: Boolean): Space {
        val others = parse(sp?.getString("list", "") ?: "")
        val id = "s" + System.currentTimeMillis().toString(36)
        val made = Space(id, clean(name).ifEmpty { "Space " + (others.size + 1) }, COLOURS[others.size % COLOURS.size], isolated)
        save(others + made)
        return made
    }

    fun rename(id: String, name: String) {
        if (id == MAIN) return
        save(parse(sp?.getString("list", "") ?: "").map { if (it.id == id) it.copy(name = clean(name).ifEmpty { it.name }) else it })
    }

    fun recolour(id: String, colour: Int) {
        if (id == MAIN) return
        save(parse(sp?.getString("list", "") ?: "").map { if (it.id == id) it.copy(colour = colour) else it })
    }

    fun remove(id: String) {
        if (id == MAIN) return
        save(parse(sp?.getString("list", "") ?: "").filter { it.id != id })
        if (current == id) current = MAIN
    }

    private fun save(list: List<Space>) {
        sp?.edit()?.putString("list", format(list))?.apply()
    }

    /** A name fit to be kept on one line. */
    fun clean(name: String): String =
        name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim().take(24)

    fun format(list: List<Space>): String = list.filter { !it.isMain }.joinToString("\n") {
        listOf(it.id, clean(it.name), it.colour.toString(), if (it.isolated) "1" else "0").joinToString("\t")
    }

    fun parse(text: String): List<Space> = text.split('\n').mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size < 3 || parts[0].isBlank()) return@mapNotNull null
        val colour = parts[2].toIntOrNull() ?: return@mapNotNull null
        Space(parts[0], parts[1], colour, parts.getOrNull(3) == "1")
    }

    /** The remembered tabs as lines to keep: each one's space and address. */
    fun formatTabs(pairs: List<Pair<String, String>>): String =
        pairs.joinToString("\n") { (space, url) -> space.replace('\t', ' ') + "\t" + url }

    /**
     * Which space each tab that is coming back belongs in. The list Bab opens
     * with can drop addresses (a crash, a sign-in page), so each address takes
     * the first remembered entry with the same address that is not used yet;
     * one with none goes to Main.
     */
    fun spacesFor(urls: List<String>, saved: String, known: Set<String>): List<String> {
        val entries = saved.split('\n').mapNotNull { line ->
            val at = line.indexOf('\t')
            if (at < 0) null else line.substring(0, at) to line.substring(at + 1)
        }.toMutableList()
        return urls.map { url ->
            val i = entries.indexOfFirst { it.second == url }
            if (i < 0) MAIN else {
                val space = entries.removeAt(i).first
                if (space in known) space else MAIN
            }
        }
    }

    /** The tab to go to next in the same space, or null at either end. */
    fun neighbour(spaceOf: List<String>, current: Int, delta: Int, wrap: Boolean): Int? {
        if (current !in spaceOf.indices) return null
        val space = spaceOf[current]
        val same = spaceOf.indices.filter { spaceOf[it] == space }
        val at = same.indexOf(current)
        if (same.size < 2) return null
        val next = at + delta
        return when {
            next in same.indices -> same[next]
            wrap -> same[(next + same.size) % same.size]
            else -> null
        }
    }
}
