package com.islamws.bab

/**
 * Which downloads he has picked in the list, by id, so a pick survives the
 * list being refreshed every second. Empty means the list is not in picking
 * mode at all.
 */
class Selection {

    private val picked = LinkedHashSet<Long>()

    val active: Boolean get() = picked.isNotEmpty()
    val size: Int get() = picked.size
    val ids: Set<Long> get() = LinkedHashSet(picked)

    fun contains(id: Long): Boolean = id in picked

    fun toggle(id: Long) {
        if (!picked.remove(id)) picked.add(id)
    }

    fun add(id: Long) {
        picked.add(id)
    }

    /** True when every one of [shown] is picked. */
    fun allOf(shown: Collection<Long>): Boolean = shown.isNotEmpty() && picked.containsAll(shown)

    /**
     * "All": picks everything shown, or, when everything shown is already
     * picked, lets go of all of it.
     */
    fun toggleAll(shown: Collection<Long>) {
        if (allOf(shown)) picked.removeAll(shown.toSet()) else picked.addAll(shown)
    }

    fun clear() {
        picked.clear()
    }

    /** Rows that are gone from the list are gone from the pick. */
    fun keepOnly(existing: Collection<Long>) {
        picked.retainAll(existing.toSet())
    }
}
