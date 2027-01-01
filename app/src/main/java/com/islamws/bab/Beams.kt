package com.islamws.bab

/**
 * The colour of each download: the same in its row, beside the prism and in
 * the notification, whatever else starts or ends. The idea is from Prism's
 * phone app (MIT, Jan Sechovec and contributors), written anew for Bab.
 */
object Beams {

    /** Violet, blue, teal, amber, red, pink. */
    val COLORS = intArrayOf(
        0xFF7B66F5.toInt(), 0xFF4C8DFF.toInt(), 0xFF22B8A7.toInt(),
        0xFFF2A93B.toInt(), 0xFFF0605D.toInt(), 0xFFE45BB5.toInt()
    )

    fun color(jobId: Long): Int = COLORS[Math.floorMod(jobId, COLORS.size.toLong()).toInt()]

    /** "3.7 MB/s", the big number over the prism. */
    fun speed(perSecond: Long): String = if (perSecond <= 0) "0 KB/s" else ShadeCard.bytes(perSecond) + "/s"

    /** "3 downloads · Wi-Fi". */
    fun line(count: Int, network: String?, word: (String) -> String = { it }): String {
        val what = if (count == 1) "1 " + word("download") else count.toString() + " " + word("downloads")
        return if (network.isNullOrEmpty()) what else "$what · $network"
    }

    /**
     * Speed from two readings a moment apart, softened so the number does not
     * jump about: most of the last value and some of the new one.
     */
    fun smooth(last: Long, doneBefore: Long, doneNow: Long, millis: Long): Long {
        if (millis <= 0) return last
        val now = ((doneNow - doneBefore).coerceAtLeast(0) * 1000 / millis)
        return if (last <= 0) now else (last * 6 + now * 4) / 10
    }
}
