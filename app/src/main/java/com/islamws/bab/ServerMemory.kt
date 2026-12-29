package com.islamws.bab

/**
 * What Bab remembers about a host that throttled it.
 *
 * A desktop manager lets him type per-server connection exceptions by hand;
 * on a phone the same lesson can be learned by itself. When a host answers
 * 429/503 to a crowd of connections, the count it refused is remembered and
 * the next download from that host starts at half of it instead of walking
 * into the same refusal. Kept as plain "host=cap" lines in settings, like
 * schedules, so no database migration is needed.
 */
object ServerMemory {

    private const val KEPT = 200

    fun decode(text: String?): Map<String, Int> {
        if (text.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        text.split("\n").forEach { line ->
            val host = line.substringBefore('=').trim().lowercase()
            val cap = line.substringAfter('=', "").trim().toIntOrNull()
            if (host.isNotEmpty() && cap != null && cap >= 1) out[host] = cap.coerceAtMost(32)
        }
        return out
    }

    fun encode(caps: Map<String, Int>): String =
        caps.entries.toList().takeLast(KEPT).joinToString("\n") { it.key + "=" + it.value }

    /** Connections to start with for [host]: what he allows, capped by memory. */
    fun capFor(text: String?, host: String, wanted: Int): Int {
        val cap = decode(text)[host.trim().lowercase()] ?: return wanted
        return wanted.coerceAtMost(cap).coerceAtLeast(1)
    }

    /**
     * The host refused or throttled [connections] at once: remember half of
     * that (never below one, never raising a cap already learned). Returns
     * the new stored text.
     */
    fun afterRefusal(text: String?, host: String, connections: Int): String {
        val name = host.trim().lowercase()
        if (name.isEmpty() || connections <= 1) return text ?: ""
        val caps = LinkedHashMap(decode(text))
        val learned = (connections / 2).coerceAtLeast(1)
        val existing = caps[name]
        caps[name] = if (existing == null) learned else minOf(existing, learned)
        return encode(caps)
    }
}
