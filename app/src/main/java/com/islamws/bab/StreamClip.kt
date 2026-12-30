package com.islamws.bab

import android.content.Context
import java.util.Locale

/**
 * "Download a part only" for a stream: the parts of an HLS playlist each say
 * how long they play (#EXTINF), so only the ones that cover the chosen time
 * are fetched. The cut falls on part edges, so the file may start a few
 * seconds before the time chosen and end a few after.
 */
object StreamClip {

    data class Span(val start: Double, val end: Double)

    /** The parts that play between [span]'s start and end, with the decoder setup kept first. */
    fun pick(parts: List<StreamPlaylist.Part>, span: Span): List<StreamPlaylist.Part> {
        val out = ArrayList<StreamPlaylist.Part>()
        var at = 0.0
        for (part in parts) {
            if (part.init) {
                out.add(part)
                continue
            }
            val ends = at + part.seconds
            if (ends > span.start && at < span.end) out.add(part)
            at = ends
            if (at >= span.end) break
        }
        return out
    }

    /** How long the whole stream plays, in seconds (0 when the playlist does not say). */
    fun length(parts: List<StreamPlaylist.Part>): Double = parts.filter { !it.init }.sumOf { it.seconds }

    /** "90", "1:30" or "1:02:30" as seconds, or null. */
    fun seconds(text: String): Double? {
        val bits = text.trim().split(':')
        if (bits.isEmpty() || bits.size > 3 || bits.any { it.isBlank() }) return null
        var total = 0.0
        for ((i, bit) in bits.withIndex()) {
            val n = bit.trim().toDoubleOrNull() ?: return null
            if (n < 0) return null
            if (i > 0 && n >= 60) return null
            total = total * 60 + n
        }
        return total
    }

    /** "1:30 - 4:00" (or with "to", or a comma) as a span, or null when it makes no sense. */
    fun span(text: String): Span? {
        val bits = text.trim().split(Regex("\\s*(?:-|–|to|,|إلى|الى|لـ)\\s*")).filter { it.isNotBlank() }
        if (bits.size != 2) return null
        val start = seconds(bits[0]) ?: return null
        val end = seconds(bits[1]) ?: return null
        return if (end > start) Span(start, end) else null
    }

    fun format(seconds: Double): String {
        val s = seconds.toLong().coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    fun label(span: Span): String = format(span.start) + " – " + format(span.end)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("bab_clips", Context.MODE_PRIVATE)

    fun get(ctx: Context, id: Long): Span? {
        val p = prefs(ctx)
        if (!p.contains("s$id")) return null
        return Span(p.getFloat("s$id", 0f).toDouble(), p.getFloat("e$id", 0f).toDouble()).takeIf { it.end > it.start }
    }

    fun save(ctx: Context, id: Long, span: Span) {
        prefs(ctx).edit().putFloat("s$id", span.start.toFloat()).putFloat("e$id", span.end.toFloat()).apply()
    }

    fun clear(ctx: Context, id: Long) {
        prefs(ctx).edit().remove("s$id").remove("e$id").apply()
    }
}
