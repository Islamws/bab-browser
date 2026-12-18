package com.islamws.bab

/**
 * What the stack of tab cards does when the list of tabs changes under it:
 * which cards are on their way in, which are on their way out, and how far each
 * card that stays has to travel to reach its new place.
 *
 * A card must never jump. The ones under a closed card rise to close the gap,
 * and the ones under a new card slide down to make room, so the change has a
 * direction instead of appearing already done.
 *
 * The arithmetic lives here on its own so it can be checked without a screen.
 */
object StackShift {

    /** One card's part in a change of the stack, keyed by card id. */
    data class Plan(
        /** How far each staying card starts from its new place, in pixels. */
        val slide: Map<Int, Int>,
        /** Cards that were not in the stack before: they ease in, not slide. */
        val arriving: Set<Int>,
        /** Cards that are no longer in the stack: they fade where they stand. */
        val leaving: Set<Int>
    )

    /**
     * Works out the change from where the cards were to where they now belong.
     *
     * A card that keeps its place exactly does not move at all: closing a tab
     * low down must not shift the cards above it by a pixel. A card that would
     * have to travel further than [maxSlide] starts closer instead, so sweeping
     * twenty tabs slides like a sweep and not like a blur.
     */
    fun plan(oldTops: Map<Int, Int>, newTops: Map<Int, Int>, maxSlide: Int): Plan {
        val slide = HashMap<Int, Int>()
        val arriving = HashSet<Int>()
        val leaving = HashSet<Int>()
        val limit = maxSlide.coerceAtLeast(0)
        newTops.forEach { (id, now) ->
            val before = oldTops[id]
            if (before == null) {
                arriving.add(id)
            } else {
                val travel = (before - now).coerceIn(-limit, limit)
                if (travel != 0) slide[id] = travel
            }
        }
        oldTops.keys.forEach { id -> if (!newTops.containsKey(id)) leaving.add(id) }
        return Plan(slide, arriving, leaving)
    }
}
