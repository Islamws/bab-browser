package com.islamws.bab

/**
 * Which tabs to put to sleep. A tab he has not looked at for half an hour
 * lets its page go and keeps only its address and history, and wakes up
 * where it was when he goes back to it. The tab he is on, a tab playing
 * sound and a tab with nothing loaded are never put to sleep.
 */
object TabSleep {

    const val AFTER_MS = 30L * 60 * 1000

    class Candidate(val id: Int, val current: Boolean, val sound: Boolean, val asleep: Boolean,
                    val hasPage: Boolean, val lastSeen: Long)

    fun toSleep(tabs: List<Candidate>, now: Long, all: Boolean = false): List<Int> =
        tabs.filter { tab ->
            !tab.current && !tab.sound && !tab.asleep && tab.hasPage &&
                (all || now - tab.lastSeen >= AFTER_MS)
        }.map { it.id }
}
