package com.islamws.bab

/**
 * The last few decisions Bab made about a page he asked for.
 *
 * Guessing at why a link did not open has cost two builds. Every main-frame
 * navigation now leaves a line here: the address, whether it was allowed, and
 * the rule that stopped it, if one did. The record is short on purpose, newest
 * first, and it is shown in Settings rather than written to a file.
 */
object NavLog {

    /** How many steps are kept: enough to cover one page and the link he tapped. */
    const val KEEP = 30

    /** One decision: what was asked for, what Bab did, and why. */
    data class Step(val url: String, val what: String, val why: String)

    private val steps = ArrayList<Step>()

    fun record(url: String, what: String, why: String) {
        if (url.isBlank()) return
        synchronized(steps) {
            steps.add(0, Step(short(url), what, why))
            while (steps.size > KEEP) steps.removeAt(steps.size - 1)
        }
    }

    /** Newest first. */
    fun recent(): List<Step> = synchronized(steps) { ArrayList(steps) }

    fun clear() {
        synchronized(steps) { steps.clear() }
    }

    /** An address short enough for a row, with the query kept: it names the link. */
    fun short(url: String): String {
        val clean = url.substringBefore('#')
        return if (clean.length <= 96) clean else clean.take(93) + "…"
    }
}
