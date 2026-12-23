package com.islamws.bab

/**
 * The two questions a tab switcher has to answer when there are twenty-eight
 * tabs and twenty of them are empty: is this one empty, and what is left after a
 * sweep.
 */
object Tabs {

    /** A tab that never went anywhere: no address, or the blank one. */
    fun isBlank(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        return clean.isEmpty() || clean == "about:blank" || clean == "about:newtab"
    }

    /**
     * What "close empty" would leave. The tab he is looking at is kept even when
     * it is empty, because a sweep must never leave him staring at nothing.
     */
    fun remainingAfterEmptySweep(urls: List<String>, currentIndex: Int): Int {
        if (urls.isEmpty()) return 0
        var left = 0
        urls.forEachIndexed { index, url ->
            if (!isBlank(url) || index == currentIndex) left++
        }
        return left
    }

    /**
     * Two addresses for the same page: http or https, with or without "www."
     * or a closing slash, and without the #part that only moves down the page.
     */
    fun sameAddress(a: String?, b: String?): Boolean {
        if (isBlank(a) || isBlank(b)) return false
        return plain(a!!) == plain(b!!)
    }

    private fun plain(url: String): String =
        url.trim().substringBefore('#')
            .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^www\\.", RegexOption.IGNORE_CASE), "")
            .trimEnd('/')
            .lowercase()
}
