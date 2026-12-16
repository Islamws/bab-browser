package com.islamws.bab

/**
 * Reads an HLS master playlist well enough to answer one question: does this
 * stream keep its sound in a separate playlist, and where is it?
 *
 * Only the plain case is understood. Anything encrypted or unusual is reported
 * as such rather than half handled.
 */
object StreamPlaylist {

    data class Variant(
        val uri: String,
        val bandwidth: Long,
        val height: Int,
        val audioGroup: String?
    )

    data class Audio(val uri: String, val name: String, val isDefault: Boolean)

    data class Master(
        val variants: List<Variant>,
        val audio: Map<String, Audio>
    )

    fun isMaster(text: String): Boolean = text.contains("#EXT-X-STREAM-INF")

    fun isEncrypted(text: String): Boolean =
        text.contains("#EXT-X-KEY") && !text.contains("METHOD=NONE")

    fun parseMaster(text: String): Master {
        val lines = text.lines().map { it.trim() }
        val variants = ArrayList<Variant>()
        val audio = LinkedHashMap<String, Audio>()

        lines.forEach { line ->
            if (line.startsWith("#EXT-X-MEDIA")) {
                val attributes = attributes(line)
                if (attributes["TYPE"].equals("AUDIO", true)) {
                    val group = attributes["GROUP-ID"] ?: return@forEach
                    val uri = attributes["URI"] ?: return@forEach
                    val entry = Audio(
                        uri,
                        attributes["NAME"] ?: "Audio",
                        attributes["DEFAULT"].equals("YES", true)
                    )
                    // One group can hold several languages; the one marked
                    // default is the one the site would have played.
                    val existing = audio[group]
                    if (existing == null || (!existing.isDefault && entry.isDefault)) {
                        audio[group] = entry
                    }
                }
            }
        }

        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val attributes = attributes(line)
                val next = lines.getOrNull(index + 1)?.takeIf { it.isNotEmpty() && !it.startsWith("#") }
                if (next != null) {
                    val resolution = attributes["RESOLUTION"] ?: ""
                    val height = resolution.substringAfter('x', "").toIntOrNull() ?: 0
                    variants.add(
                        Variant(
                            next,
                            attributes["BANDWIDTH"]?.toLongOrNull() ?: 0L,
                            height,
                            attributes["AUDIO"]
                        )
                    )
                }
            }
            index++
        }
        return Master(variants, audio)
    }

    /** The best picture, and the sound that belongs to it. */
    fun choose(master: Master): Pair<Variant?, Audio?> {
        val best = master.variants.maxByOrNull { it.bandwidth }
        val group = best?.audioGroup
        val sound = when {
            group == null -> null
            master.audio[group] != null -> master.audio[group]
            else -> master.audio.values.firstOrNull { it.isDefault } ?: master.audio.values.firstOrNull()
        }
        return best to sound
    }

    /** The initialisation segment of an fMP4 stream, when it declares one. */
    fun mapUri(text: String): String? =
        text.lines().map { it.trim() }
            .firstOrNull { it.startsWith("#EXT-X-MAP") }
            ?.let { line -> Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) }

    /**
     * The parts of a stream, in order. A fragmented MP4 stream keeps its decoder
     * setup in an #EXT-X-MAP segment, and a file joined without it has no moov,
     * so it is put first instead of being dropped with the other # lines.
     */
    fun segments(text: String): List<String> {
        val parts = ArrayList<String>()
        mapUri(text)?.let { parts.add(it) }
        text.lines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { parts.add(it) }
        return parts
    }

    private fun attributes(line: String): Map<String, String> {
        val body = line.substringAfter(':', "")
        val out = HashMap<String, String>()
        var index = 0
        while (index < body.length) {
            val equals = body.indexOf('=', index)
            if (equals < 0) break
            val key = body.substring(index, equals).trim().removePrefix(",")
            var value: String
            if (equals + 1 < body.length && body[equals + 1] == '"') {
                val close = body.indexOf('"', equals + 2)
                if (close < 0) break
                value = body.substring(equals + 2, close)
                index = close + 1
            } else {
                val comma = body.indexOf(',', equals + 1)
                value = if (comma < 0) body.substring(equals + 1) else body.substring(equals + 1, comma)
                index = if (comma < 0) body.length else comma
            }
            out[key] = value
        }
        return out
    }
}
