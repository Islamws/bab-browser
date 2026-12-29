package com.islamws.bab

/**
 * One piece of a file: the bytes from [start] to [end], and how far into it Bab
 * has already written. Its offset is kept so a dropped connection asks for the
 * rest instead of starting the piece again.
 */
class Piece(val idx: Int, val start: Long, @Volatile var end: Long, var done: Long) {

    val length: Long get() = end - start + 1

    /** Where the next request for this piece begins. */
    val from: Long get() = start + done

    val finished: Boolean get() = done >= length

    /** Bytes of this piece not yet written. */
    val remaining: Long get() = (end - from + 1).coerceAtLeast(0)

    fun toPart() = Part(idx, start, end, done)
}

/**
 * Cutting a piece that is not moving.
 *
 * This host throttles every connection to about 100 KB/s and drops the slow
 * ones, so a piece that dies twice at the same offset without writing a byte is
 * asked for as two smaller ranges instead. Only a piece already at the floor, or
 * a file that has been cut too many times, is given up on.
 */
object Pieces {

    /** How much of a file is fetched on one connection before more are added. */
    const val FIRST_SLICE = 1024L * 1024

    /**
     * How many connections a file of this size is worth.
     *
     * His own choice wins when he has made one. Otherwise a small file is one
     * connection - splitting it costs more than it saves - and a large one gets
     * several, because a single connection to a host that caps each one is what
     * makes a fast line feel slow.
     */
    fun connectionsFor(fixed: Int, total: Long): Int {
        val wanted = when {
            fixed > 0 -> fixed
            total >= 4L * 1024 * 1024 -> 8
            total >= 1L * 1024 * 1024 -> 4
            else -> 1
        }
        // Never more connections than there is work for: half a megabyte each.
        val bySize = (total / MIN_PIECE).toInt().coerceAtLeast(1)
        return wanted.coerceAtMost(bySize).coerceIn(1, 32)
    }

    /**
     * How many pieces what is left of a file can be cut into, which is not the
     * same question as how many connections the whole file is worth.
     *
     * The first slice is already gone by the time this is asked, so a 2.7 MB
     * file has 1.7 MB left: four pieces of it would each be smaller than a
     * piece is allowed to be, and asking for four would leave it on the one
     * connection it started with. Three pieces of what is actually there is the
     * right answer, and it is the difference between a small file fanning out
     * and a small file crawling.
     */
    fun piecesFor(left: Long, wanted: Int): Int =
        (left / MIN_PIECE).toInt().coerceAtMost(wanted).coerceAtLeast(1)

    /**
     * How much of a file the first connection fetches before the rest is cut.
     *
     * One connection has to prove the server serves pieces before a crowd is
     * asked for them, but on a small file a whole megabyte is a third of it and
     * the cut arrives when there is almost nothing left to cut. So the first
     * slice is an eighth of a small file, and never less than one piece.
     */
    fun firstSlice(total: Long): Long = minOf(FIRST_SLICE, maxOf(MIN_PIECE, total / 8))

    /** No piece is made smaller than this. */
    const val MIN_PIECE = 512L * 1024

    /** Enough cuts for a throttled file, and never a spiral. */
    const val MAX_SPLITS = 24

    /** Work-stealing cuts in one download: enough to balance, never a spiral. */
    const val MAX_STEALS = 64

    /** Tries at one offset before the piece is cut. */
    const val SPLIT_AFTER = 2

    /** Tries at one offset on a piece that cannot be cut any smaller. */
    const val GIVE_UP_AFTER = 4

    /**
     * No byte anywhere in the job for this long, with nothing open, and it is
     * not coming back. Ten minutes, not two: a phone changes network, a tunnel
     * eats a link, and a transfer that was receiving is not a dead one.
     */
    const val SILENCE_MS = 600_000L

    /**
     * How long the job waits on its connections after the last byte from any
     * of them, before it stops waiting. Counted from the last byte, never from
     * the start: a 1.7 GB file takes far longer than this to come in, and a
     * wait counted from the start ended it halfway and called it finished.
     */
    const val HUNG_MS = 150_000L

    /** True once nothing has arrived for [HUNG_MS]. */
    fun hung(lastByteAt: Long, now: Long): Boolean = now - lastByteAt > HUNG_MS

    /**
     * Every byte of [total] is in: the pieces cover the file from the first
     * byte to the last with no gap, and each is finished. The file's length
     * says nothing, since it is set to the full size before the first byte.
     */
    fun allArrived(pieces: List<Piece>, total: Long): Boolean {
        if (total <= 0 || pieces.isEmpty()) return false
        var next = 0L
        for (p in pieces.sortedBy { it.start }) {
            if (p.start > next) return false
            if (!p.finished) return false
            next = maxOf(next, p.end + 1)
        }
        return next >= total
    }

    /**
     * The piece cut in two at the middle of what is left of it: the first half
     * keeps the bytes already written, the tail starts where the first ends. Null
     * when it is already as small as a piece may be.
     */
    /**
     * One connection has already delivered [FIRST_SLICE] bytes of this piece, so
     * the server is happy with a range. What is left is handed out as [count]
     * pieces for the other connections, and the head keeps exactly the bytes
     * already written.
     */
    fun cutRest(piece: Piece, count: Int, firstIndex: Int): Pair<Piece, List<Piece>>? {
        val left = piece.end - piece.from + 1
        if (count < 2 || left < MIN_PIECE * count) return null
        val head = Piece(piece.idx, piece.start, piece.from - 1, piece.done)
        val slice = (left + count - 1) / count
        val tails = ArrayList<Piece>()
        var at = piece.from
        var index = firstIndex
        while (at <= piece.end) {
            val end = minOf(at + slice - 1, piece.end)
            tails.add(Piece(index++, at, end, 0))
            at = end + 1
        }
        return head to tails
    }

    /**
     * The active piece with the most left to fetch, if it can be halved into
     * two real pieces. An idle connection steals from this one, so no worker
     * sits finished while another crawls through the tail of the file - the
     * dynamic segmentation a desktop manager does and Bab used to miss.
     */
    fun largestStealable(active: List<Piece>): Piece? =
        active.filter { !it.finished && it.remaining >= MIN_PIECE * 2 }
            .maxByOrNull { it.remaining }

    /**
     * Steals the second half of what is left of [piece] for an idle worker.
     * The piece itself is shortened in place - its worker sees the new end
     * and stops there - and the tail is returned for the thief. Null when
     * what is left is too small to halve into real pieces.
     */
    fun steal(piece: Piece, tailIndex: Int): Piece? {
        val left = piece.remaining
        if (left < MIN_PIECE * 2) return null
        val mid = piece.from + (left - 1) / 2
        if (mid < piece.from || mid >= piece.end) return null
        val tail = Piece(tailIndex, mid + 1, piece.end, 0)
        piece.end = mid
        return tail
    }

    fun split(piece: Piece, tailIndex: Int): Pair<Piece, Piece>? {
        val left = piece.end - piece.from + 1
        // Both halves must still be a real piece: cutting below the floor only
        // makes more connections, not more speed.
        if (left < MIN_PIECE * 2) return null
        // Both halves keep at least the floor: (left - 1) / 2 rounds down.
        val mid = piece.from + (left - 1) / 2
        if (mid < piece.from || mid >= piece.end) return null
        val head = Piece(piece.idx, piece.start, mid, piece.done)
        val tail = Piece(tailIndex, mid + 1, piece.end, 0)
        return head to tail
    }
}
