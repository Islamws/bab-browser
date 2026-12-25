package com.islamws.bab

/** History comes a page at a time, so every page he ever visited can be reached. */
object HistoryPaging {
    const val PAGE = 200
    /** How close to the end of the list the next page is asked for. */
    const val AHEAD = 30

    fun pages(count: Int): String = Lang.t(if (count == 1) "1 page" else "$count pages")
}
