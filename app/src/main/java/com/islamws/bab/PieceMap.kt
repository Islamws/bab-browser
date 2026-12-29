package com.islamws.bab

/**
 * The little map under a download row: one segment per piece, as wide as the
 * piece's share of the file and as filled as the piece is done. It makes the
 * several connections visible instead of one anonymous bar.
 */
object PieceMap {

    class Segment(val weight: Float, val fraction: Float)

    fun segments(parts: List<Part>, total: Long): List<Segment> {
        if (total <= 0 || parts.isEmpty()) return emptyList()
        return parts.sortedBy { it.start }.mapNotNull { part ->
            val length = part.end - part.start + 1
            if (length <= 0) return@mapNotNull null
            Segment(
                weight = (length.toFloat() / total.toFloat()).coerceIn(0.01f, 1f),
                fraction = (part.done.toFloat() / length.toFloat()).coerceIn(0f, 1f)
            )
        }
    }
}
