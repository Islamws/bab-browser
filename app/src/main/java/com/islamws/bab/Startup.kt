package com.islamws.bab

/**
 * What Bab opens with. A build that crashed on its way up must not come back to
 * the same page and crash again: one bad tab is enough to make a phone unusable
 * if every restart walks straight back into it. So the start after a crash is a
 * plain blank tab, and the tabs he had are kept in memory only until the next
 * successful close.
 */
object Startup {

    class Plan(val tabs: List<String>, val recoveredFromCrash: Boolean)

    /**
     * The tabs to open: the ones he had, unless the last run ended in a crash, in
     * which case nothing is restored and he is told why.
     */
    fun plan(restored: List<String>, crashedLastRun: Boolean): Plan {
        if (crashedLastRun) return Plan(emptyList(), true)
        val clean = restored.filter {
            it.isNotBlank() && !it.startsWith("data:") && !GoogleSignIn.isSignIn(it)
        }
        return Plan(clean, false)
    }

    /** What he reads when a crash took his tabs. */
    const val RECOVERED = "Bab closed the tabs it had after a crash. Open a page and carry on."
}
