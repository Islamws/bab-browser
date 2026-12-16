package com.islamws.bab

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Turns what he types into a page address, and picks a sane file name for a
 * link. Pure functions so the unit tests can check them without a device.
 */
object Urls {

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
    private val HOSTISH = Regex("^[A-Za-z0-9][A-Za-z0-9.-]*\\.[A-Za-z]{2,}(:[0-9]+)?$")
    private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:[0-9]+)?$")

    fun searchUrl(query: String, engine: Int): String {
        val q = URLEncoder.encode(query, "UTF-8")
        return when (engine) {
            Prefs.ENGINE_DUCK -> "https://duckduckgo.com/?q=$q"
            Prefs.ENGINE_BING -> "https://www.bing.com/search?q=$q"
            else -> "https://www.google.com/search?q=$q"
        }
    }

    fun looksLikeUrl(input: String): Boolean {
        val t = input.trim()
        if (t.isEmpty() || t.contains(' ')) return false
        if (t.startsWith("about:") || t.startsWith("data:") || t.startsWith("file:")) return true
        if (SCHEME.containsMatchIn(t)) return true
        val hostPart = t.substringBefore('/')
        if (!hostPart.contains('.')) return false
        return HOSTISH.matches(hostPart) || IPV4.matches(hostPart)
    }

    /** What the address bar should load for what he typed. */
    fun normalize(input: String, engine: Int): String {
        val t = input.trim()
        if (t.isEmpty()) return ""
        if (looksLikeUrl(t)) {
            return if (SCHEME.containsMatchIn(t)) t else "https://$t"
        }
        return searchUrl(t, engine)
    }

    /** The bare site name shown on the pill. */
    fun host(url: String?): String {
        if (url.isNullOrBlank()) return ""
        if (url == "about:blank") return ""
        return try {
            val h = URI(url).host
            if (h.isNullOrBlank()) "" else h.removePrefix("www.")
        } catch (e: Exception) {
            ""
        }
    }

    /** Host plus path, for the address field and the history list. */
    fun pretty(url: String?): String {
        if (url.isNullOrBlank() || url == "about:blank") return ""
        return try {
            val u = URI(url)
            val host = u.host?.removePrefix("www.") ?: return url
            val path = u.rawPath ?: ""
            val query = if (u.rawQuery.isNullOrEmpty()) "" else "?" + u.rawQuery
            (host + path + query).removeSuffix("/")
        } catch (e: Exception) {
            url
        }
    }

    /** The readable address, with any percent-encoded part decoded. */
    fun prettyReadable(url: String?): String {
        val shown = pretty(url)
        return if (shown.contains('%')) readableName(shown) else shown
    }

    fun extensionFor(mime: String?): String? = when {
        mime == null -> null
        mime.lowercase().contains("mpegurl") -> ".m3u8"
        mime.lowercase() == "application/vnd.apple.mpegurl" -> ".m3u8"
        mime == "application/dash+xml" -> ".mpd"
        mime == "video/mp4" -> ".mp4"
        mime == "video/webm" -> ".webm"
        mime == "audio/mpeg" -> ".mp3"
        mime == "audio/mp4" -> ".m4a"
        mime == "application/pdf" -> ".pdf"
        mime == "application/zip" -> ".zip"
        mime == "image/jpeg" -> ".jpg"
        mime == "image/png" -> ".png"
        mime == "image/gif" -> ".gif"
        mime == "image/webp" -> ".webp"
        mime == "text/plain" -> ".txt"
        mime == "application/json" -> ".json"
        else -> null
    }

    /**
     * The name to save a link under: the server's suggestion first, then the
     * last part of the address, then a generic name with the right ending.
     */
    /** The same name with a different ending, and nothing else touched. */
    fun withEnding(name: String, ending: String): String {
        val clean = ending.removePrefix(".")
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0 && name.substring(dot + 1).length in 1..6) name.substring(0, dot) else name
        return base + "." + clean
    }

    fun fileNameFrom(url: String, contentDisposition: String?, mime: String?): String {
        val fromHeader = fileNameFromDisposition(contentDisposition)
        if (fromHeader != null) return diskName(fromHeader, url, mime)
        return diskName(null, url, mime)
    }

    /**
     * The name a file is actually written under. This is the only place a name
     * is decided, because a name that is still percent-encoded, or that has no
     * ending, is a file no other app can make sense of. It decodes, drops
     * anything a file system refuses, keeps the ending the server gave, and
     * invents one from the kind of file or the address when there is none.
     */
    fun diskName(raw: String?, url: String, mime: String?): String {
        val fromUrl = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        val source = raw?.takeIf { it.isNotBlank() } ?: fromUrl
        var name = cleanInvisible(readableName(source)).trim()
        name = name.substringBefore('?').substringBefore('#')
        name = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        name = name.replace(Regex("\\s+"), " ").trim().trimEnd('.', ' ')
        name = endingToTheBack(name)

        var base = name
        var ext = ""
        val dot = name.lastIndexOf('.')
        if (dot > 0) {
            val tail = name.substring(dot + 1)
            if (tail.length in 1..6 && tail.all { it.isLetterOrDigit() }) {
                ext = "." + tail.lowercase()
                base = name.substring(0, dot).trim()
            }
        }
        if (ext.isEmpty()) {
            ext = extensionFor(mime) ?: extensionFromUrl(url) ?: ".bin"
        }
        if (base.isBlank() || base.matches(Regex("^[0-9]+$"))) {
            base = host(url).ifEmpty { "bab" } + "-download"
        }
        if (base.length > 96) base = base.take(96).trimEnd('.', ' ')
        return base + ext
    }

    /** The endings Bab knows by name, so a stray one can be put where it belongs. */
    private val KNOWN_ENDINGS = setOf(
        "mp4", "mkv", "avi", "mov", "m4v", "webm", "ts", "flv", "mp3", "m4a", "aac", "ogg",
        "opus", "wav", "flac", "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "pdf",
        "zip", "rar", "7z", "apk", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "srt", "vtt"
    )

    /**
     * A name a server sends as "mp4.اسم الحلقة" has its ending in front of the
     * name. It belongs at the back, after the name and after a dot, so the file
     * reads the way he expects and other apps know what it is.
     */
    fun endingToTheBack(name: String): String {
        val dot = name.indexOf('.')
        if (dot <= 0 || dot > 6) return name
        val head = name.substring(0, dot).lowercase()
        val rest = name.substring(dot + 1).trim()
        if (head !in KNOWN_ENDINGS || rest.isEmpty()) return name
        if (rest.lowercase().endsWith("." + head)) return rest
        return rest + "." + head
    }

    /** Characters that are not allowed in a request path but are fine in a name. */
    private val NOT_IN_A_REQUEST = setOf('[', ']', '{', '}', '|', '^', '`', '<', '>', '"', ' ', '\\')

    /**
     * The address as it has to go on the wire. A server may hand out a path with
     * square brackets in it - "[SHOOF.VIP]_episode.mp4" - which is legal in a
     * file name and not in a URI path: a strict parser refuses the whole address
     * and no request is ever made. The brackets are encoded for the request and
     * the name keeps them.
     */
    fun encodedRequest(url: String): String {
        val builder = StringBuilder(url.length + 16)
        for (ch in url) {
            if (ch in NOT_IN_A_REQUEST) {
                builder.append('%')
                builder.append(String.format(java.util.Locale.US, "%02X", ch.code))
            } else {
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    /** Control and direction marks have no place in a file name: they show as boxes. */
    fun cleanInvisible(raw: String): String = raw.replace(Regex("[\\p{Cf}\\p{Cc}]"), "")

    /**
     * A name with the ending added and nothing else touched. A name that
     * already ends in one is returned exactly as it came: the repair may only
     * append an ending, never rewrite what the server sent.
     */
    fun withEnding(raw: String?, mime: String?, url: String): String {
        val name = cleanInvisible(readableName(raw)).trim().trimEnd('.', ' ')
        if (name.isEmpty()) return diskName(null, url, mime)
        val dot = name.lastIndexOf('.')
        if (dot > 0) {
            val tail = name.substring(dot + 1)
            if (tail.length in 1..6 && tail.all { it.isLetterOrDigit() }) return name
        }
        val ext = extensionFor(mime) ?: extensionFromUrl(url) ?: ".bin"
        return name + ext
    }

    /** The ending the address itself carries, if it carries one. */
    fun extensionFromUrl(url: String): String? {
        val last = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        val dot = last.lastIndexOf('.')
        if (dot <= 0 || dot == last.length - 1) return null
        val tail = last.substring(dot + 1)
        return if (tail.length in 1..5 && tail.all { it.isLetterOrDigit() }) "." + tail.lowercase() else null
    }

    fun fileNameFromDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val star = Regex("filename\\*\\s*=\\s*[^']*'[^']*'([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (star != null) {
            val raw = try {
                URLDecoder.decode(star.groupValues[1].trim(), "UTF-8")
            } catch (e: Exception) {
                star.groupValues[1].trim()
            }
            return cleanName(raw)
        }
        val plain = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(header)
            ?: Regex("filename\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (plain != null) return cleanName(plain.groupValues[1].trim())
        return null
    }

    /**
     * A name that can be shown and saved. Servers send Arabic and other
     * non-Latin names percent-encoded in the plain filename field as well as in
     * filename*, so anything that looks encoded is decoded before it is used.
     */
    fun readableName(raw: String?): String {
        if (raw == null || raw.isBlank()) return ""
        var name: String = raw
        // An escape can lose its leading sign on the way to us, which leaves
        // "D8%AA%D8%B1..." - still an encoded name, so it is put back before
        // decoding rather than shown to him as it is.
        if (Regex("^[0-9A-Fa-f]{2}(%[0-9A-Fa-f]{2})+").containsMatchIn(name)) name = "%" + name
        // Some servers encode a name twice, so one pass leaves "%D8%AA..." on
        // disk and the player shows that instead of the name. Decode until it
        // stops changing, a few passes at most.
        val encoded = name.contains('%')
        for (pass in 0 until 3) {
            if (!name.contains('%')) break
            val next = decodeEscapes(name)
            if (next == name) break
            name = next
        }
        // In an encoded name a plus stands for a space; in a plain one it is a
        // plus, as in "C++.pdf".
        if (encoded) name = name.replace('+', ' ')
        return name
    }

    /**
     * Percent escapes decoded as UTF-8, without touching anything that is not an
     * escape: a name with a real percent in it ("50%off") is left alone, and a
     * run that does not decode to real text keeps its original spelling.
     */
    fun decodeEscapes(text: String): String {
        val out = StringBuilder()
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%' && i + 2 < text.length + 0 && i + 2 <= text.length - 1 &&
                isHex(text[i + 1]) && isHex(text[i + 2])
            ) {
                bytes.write(text.substring(i + 1, i + 3).toInt(16))
                i += 3
                continue
            }
            if (bytes.size() > 0) {
                out.append(decodeRun(bytes.toByteArray()))
                bytes.reset()
            }
            out.append(c)
            i++
        }
        if (bytes.size() > 0) out.append(decodeRun(bytes.toByteArray()))
        return out.toString()
    }

    private fun decodeRun(run: ByteArray): String {
        val text = String(run, Charsets.UTF_8)
        // A broken run is not text: keep the bytes as they were spelled.
        return if (text.contains('\uFFFD')) {
            run.joinToString("") { String.format("%%%02X", it) }
        } else {
            text
        }
    }

    private fun isHex(c: Char): Boolean =
        (c in '0'..'9') || (c in 'a'..'f') || (c in 'A'..'F')

    /**
     * What a name should read like on screen. Servers hand over slugs: dashes
     * where the spaces were, the site's own name glued on the end, the
     * extension attached to the lot. The file on disk keeps the real name; this
     * is only what he reads in the prompt and in the list.
     */
    fun displayName(raw: String?, host: String? = null): String {
        var name = cleanInvisible(readableName(raw)).trim()
        if (name.isEmpty()) return ""
        var ext = ""
        val dot = name.lastIndexOf('.')
        if (dot > 0) {
            val tail = name.substring(dot + 1)
            if (tail.length in 1..5 && tail.all { it.isLetterOrDigit() }) {
                ext = name.substring(dot)
                name = name.substring(0, dot)
            }
        }
        name = name.replace('-', ' ').replace('_', ' ').replace('+', ' ')
        val site = (host ?: "").lowercase()
            .split('.', '-', '_', '/')
            .filter { it.length > 2 && it !in setOf("www", "com", "net", "org", "cdn", "space", "site") }
        val words = name.split(Regex("\\s+")).filter { it.isNotBlank() }
        val kept = ArrayList<String>()
        for (word in words) {
            val bare = word.lowercase().trim('.', ',', '(', ')', '[', ']')
            val isSite = site.any { token -> bare == token || (token.length > 3 && bare.startsWith(token)) }
            if (isSite) continue
            if (kept.isNotEmpty() && kept.last().equals(word, true)) continue
            kept.add(word)
        }
        var text = kept.joinToString(" ").replace(Regex("\\s+"), " ").trim().trim('-', '_', '.', ' ')
        if (text.isEmpty()) text = name.trim()
        return if (ext.isEmpty()) text else text + ext
    }

    private fun cleanName(raw: String): String? {
        val name = readableName(raw).replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (name.isEmpty() || name == "." || name == "..") return null
        return if (name.length > 120) name.take(120) else name
    }

    fun isPlaylist(mime: String?, url: String): Boolean {
        val type = mime?.lowercase()
        if (type != null && (type.contains("mpegurl") || type.contains("dash+xml"))) return true
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".m3u8") || path.endsWith(".mpd")
    }
}
