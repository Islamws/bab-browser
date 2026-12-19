package com.islamws.bab

/**
 * Which site a desktop choice belongs to. Sites move between their mobile and
 * desktop hosts: m.youtube.com sends a desktop browser to www.youtube.com, and
 * www.youtube.com sends a phone back to m.youtube.com. A choice kept for the
 * exact host was lost on the way, the phone's name went out again, and the
 * page bounced between the two for ever. So the choice is kept for the site
 * without its "www." or "m.", and holds for every host under it.
 */
object DesktopSite {

    /** Labels that only say "the mobile or the plain version of this site". */
    private val VARIANTS = setOf("www", "m", "mobile", "touch", "mbasic")

    /** The site the choice is kept under: m.youtube.com and www.youtube.com are youtube.com. */
    fun key(host: String): String {
        val labels = host.lowercase().trim().trimEnd('.').split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return labels.joinToString(".")
        // en.m.wikipedia.org is en.wikipedia.org; the last two labels always stay.
        val head = labels.dropLast(2).filter { it !in VARIANTS }
        return (head + labels.takeLast(2)).joinToString(".")
    }

    /**
     * The exact hosts a choice kept before site keys might still sit under: the
     * site itself with each of the labels that only say "the mobile or the plain
     * version". Used while the old choices are being moved, so a choice he
     * already made is honoured in the moment rather than after the move.
     */
    fun legacy(host: String): List<String> {
        val site = key(host)
        if (site.isEmpty()) return emptyList()
        return VARIANTS.map { it + "." + site }
    }

    /**
     * Where to look for his choice, the most particular first: the site itself,
     * then each site it is part of. A choice for youtube.com holds for
     * consent.youtube.com too, unless that one has its own.
     */
    fun lookups(host: String): List<String> {
        val labels = key(host).split('.').filter { it.isNotEmpty() }
        if (labels.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        for (start in 0 until labels.size - 1) out.add(labels.drop(start).joinToString("."))
        if (out.isEmpty()) out.add(labels.joinToString("."))
        return out
    }
}
