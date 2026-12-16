package com.islamws.bab

/**
 * Whether to ask before a file is saved. Three things decide it: he may have the
 * file already, he may have turned the question off, and the page may have
 * started the download by itself with no tap from him. Asking about a file he
 * already has, or about something the page did on its own, is how a card ends up
 * nagging him every time he comes back.
 */
object DownloadAsk {

    enum class Choice {
        /** He has this file: say nothing at all. */
        SKIP,

        /** No question wanted: start it. */
        START,

        /** Ask, because he asked for it and does not have it. */
        ASK
    }

    fun decide(alreadyDownloaded: Boolean, askEnabled: Boolean, startedByTap: Boolean): Choice = when {
        alreadyDownloaded -> Choice.SKIP
        !askEnabled -> Choice.START
        !startedByTap -> Choice.SKIP
        else -> Choice.ASK
    }
}
