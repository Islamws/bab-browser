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

    /** An #EXT-X-KEY in force over the parts below it: a plain AES-128 key only. */
    class Key(val uri: String, val iv: ByteArray?)

    /**
     * One part of a stream: where it is, the part number that names it, the key
     * over it, and whether it is the decoder setup rather than film.
     */
    class Part(val uri: String, val sequence: Long, val key: Key?, val init: Boolean = false, val seconds: Double = 0.0)

    /** Why a stream cannot be opened. */
    enum class Block {
        /** A key only the site's own player can ask for. */
        DRM,

        /** Encrypted in a way Bab does not open, but not with a locked key. */
        OTHER
    }

    fun isMaster(text: String): Boolean = text.contains("#EXT-X-STREAM-INF")

    /**
     * Whether the stream is closed to Bab: null when its parts are plain or
     * simply not encrypted, DRM when the key belongs to a system only a site's
     * player can talk to, OTHER for an encryption Bab does not open.
     */
    fun block(text: String): Block? {
        for (line in text.lines().map { it.trim() }) {
            if (!line.startsWith("#EXT-X-KEY") && !line.startsWith("#EXT-X-SESSION-KEY")) continue
            val attributes = attributes(line)
            val method = attributes["METHOD"] ?: continue
            if (method.equals("NONE", true)) continue
            val format = attributes["KEYFORMAT"]
            if (method.equals("AES-128", true) && plainKey(format)) continue
            // A key a FairPlay or Widevine player would fetch is DRM by name;
            // anything else is encryption Bab does not open, and says so plainly.
            return if (!plainKey(format)) Block.DRM else Block.OTHER
        }
        return null
    }

    /** A key that arrives as itself, not one a FairPlay or Widevine player fetches. */
    private fun plainKey(format: String?): Boolean =
        format == null || format.isEmpty() || format.equals("identity", true)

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

    /** The parts of a stream, in order, without their keys. */
    fun segments(text: String): List<String> = parts(text).map { it.uri }

    /**
     * The parts of a stream, in order, each with the key in force over it.
     *
     * A fragmented MP4 stream keeps its decoder setup in an #EXT-X-MAP segment,
     * and a file joined without it has no moov, so it is put first instead of
     * being dropped with the other # lines. A playlist may change key part way
     * through, so a key is carried down from the tag above it rather than taken
     * once for the whole list.
     */
    fun parts(text: String): List<Part> {
        val lines = text.lines().map { it.trim() }
        var sequence = lines.firstOrNull { it.startsWith("#EXT-X-MEDIA-SEQUENCE") }
            ?.substringAfter(':', "")?.trim()?.toLongOrNull() ?: 0L
        var key: Key? = null
        var init: Part? = null
        var playing = 0.0
        val out = ArrayList<Part>()

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-KEY") -> key = keyIn(line)
                line.startsWith("#EXTINF:") ->
                    playing = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                line.startsWith("#EXT-X-MAP") -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    // The init section has no number of its own, so the first
                    // part's stands in for it when the key names no IV.
                    if (uri != null) init = Part(uri, sequence, key, init = true)
                }
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> {
                    out.add(Part(line, sequence, key, seconds = playing))
                    playing = 0.0
                    sequence++
                }
            }
        }
        return if (init == null) out else listOf(init) + out
    }

    /** The key a tag puts in force, or null when it turns encryption off. */
    private fun keyIn(line: String): Key? {
        val attributes = attributes(line)
        val method = attributes["METHOD"] ?: return null
        if (method.equals("NONE", true)) return null
        val uri = attributes["URI"] ?: return null
        return Key(uri, attributes["IV"]?.let { HlsAes.ivFrom(it) })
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
