package com.islamws.bab

import java.net.HttpURLConnection
import java.net.URL

/**
 * Stage 2: find the things on a page that can actually be downloaded.
 *
 * Two sources feed it. The browser watches the requests a page makes, and a
 * small script in the page reports the media players, links and the addresses
 * a player asks for. Everything it finds is filtered here, so a page full of
 * pictures or a video split into a thousand pieces does not flood the list.
 */
object LinkSniffer {

    private val MEDIA = listOf(
        "m3u8", "mpd", "mp4", "webm", "mkv", "mov", "m4a", "mp3", "ogg", "opus", "flac", "wav", "aac"
    )
    private val FILES = listOf(
        "pdf", "zip", "rar", "7z", "tar", "gz", "apk", "epub", "mobi", "doc", "docx",
        "xls", "xlsx", "ppt", "pptx", "csv", "srt", "vtt", "iso", "torrent"
    )

    /** Pieces of a stream: never offered on their own. */
    private val SEGMENTS = listOf("ts", "m4s", "m4v", "m4f", "cmfv", "cmfa", "aac_")

    fun extension(url: String): String {
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        val last = path.substringAfterLast('/')
        if (!last.contains('.')) return ""
        return last.substringAfterLast('.')
    }

    fun isDownloadable(url: String): Boolean {
        if (url.startsWith("data:") || url.startsWith("blob:")) return false
        val ext = extension(url)
        if (ext.isEmpty()) return false
        if (SEGMENTS.contains(ext)) return false
        return MEDIA.contains(ext) || FILES.contains(ext)
    }

    fun isStream(url: String): Boolean {
        val ext = extension(url)
        return ext == "m3u8" || ext == "mpd"
    }

    /** A short, human word for what the link is. */
    fun kind(url: String): String {
        val ext = extension(url)
        return when {
            ext == "m3u8" -> "Stream (HLS)"
            ext == "mpd" -> "Stream (DASH)"
            MEDIA.contains(ext) -> "Video or audio"
            ext == "pdf" -> "PDF"
            ext == "apk" -> "App"
            ext == "zip" || ext == "rar" || ext == "7z" || ext == "tar" || ext == "gz" -> "Archive"
            FILES.contains(ext) -> "Document"
            else -> "File"
        }
    }

    fun mimeFor(url: String): String? = when (extension(url)) {
        "m3u8" -> "application/x-mpegURL"
        "mpd" -> "application/dash+xml"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        "opus" -> "audio/opus"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "apk" -> "application/vnd.android.package-archive"
        "epub" -> "application/epub+zip"
        else -> null
    }

    data class Probe(val ok: Boolean, val size: Long, val mime: String?)

    /**
     * Asks the server how big the file is and what type it is, without
     * downloading it. Falls back to a one byte range request when a server
     * refuses HEAD.
     */
    fun probe(url: String, userAgent: String?, cookie: String? = null): Probe {
        try {
            val head = request(url, "HEAD", userAgent, cookie = cookie)
            if (head != null && head.ok && (head.size > 0 || head.mime != null)) return head
            val ranged = request(url, "GET", userAgent, cookie = cookie, ranged = true)
            if (ranged != null && ranged.ok) return ranged
            return head ?: Probe(false, 0, null)
        } catch (e: Exception) {
            return Probe(false, 0, null)
        }
    }

    /**
     * The gate every candidate has to pass before Bab offers it. A link that
     * answers as a web page, answers with nothing useful, or comes back too
     * small to be a real file is dropped rather than handed to him.
     */
    fun confirmed(probe: Probe, mime: String?): Boolean {
        if (!probe.ok) return false
        val type = probe.mime ?: mime
        if (type != null && (type.contains("text/html") || type.contains("application/json"))) return false
        if (probe.size in 1..1023) return false
        if (probe.size <= 0 && type == null) return false
        return true
    }

    data class Quality(val label: String, val url: String)

    /**
     * A stream that offers several qualities is shown as several choices, each
     * with what it is, instead of one link that silently picks for him.
     */
    fun qualities(url: String, userAgent: String?, cookie: String? = null): List<Quality> {
        val text = fetchText(url, userAgent, cookie) ?: return emptyList()
        if (!text.contains("#EXT-X-STREAM-INF")) return listOf(Quality("Stream", url))
        val lines = text.lines()
        val out = ArrayList<Quality>()
        for (index in lines.indices) {
            val line = lines[index].trim()
            if (!line.startsWith("#EXT-X-STREAM-INF")) continue
            val height = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.get(1)
            val bandwidth = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull()
            val next = lines.getOrNull(index + 1)?.trim().orEmpty()
            if (next.isEmpty() || next.startsWith("#")) continue
            val label = when {
                height != null -> height + "p" + (bandwidth?.let { "  ·  " + rate(it) } ?: "")
                bandwidth != null -> rate(bandwidth)
                else -> "Variant"
            }
            out.add(Quality(label, resolveAgainst(url, next)))
        }
        return out.ifEmpty { listOf(Quality("Stream", url)) }
    }

    private fun rate(bitsPerSecond: Long): String {
        val mbps = bitsPerSecond / 1_000_000.0
        return String.format(java.util.Locale.US, "%.1f Mbps", mbps)
    }

    fun resolveAgainst(base: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        val root = base.substringBefore('?').substringBeforeLast('/')
        if (relative.startsWith("/")) {
            val scheme = base.substringBefore("://")
            val host = base.substringAfter("://").substringBefore('/')
            return "$scheme://$host$relative"
        }
        return "$root/$relative"
    }

    fun fetchText(url: String, userAgent: String?, cookie: String? = null): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(Urls.encodedRequest(url)).openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.instanceFollowRedirects = true
            if (!userAgent.isNullOrEmpty()) connection.setRequestProperty("User-Agent", userAgent)
            if (!cookie.isNullOrEmpty()) connection.setRequestProperty("Cookie", cookie)
            connection.connect()
            if (connection.responseCode !in 200..299) null
            else connection.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (ignored: Exception) {
                // already gone
            }
        }
    }

    private fun request(
        url: String,
        method: String,
        userAgent: String?,
        cookie: String? = null,
        ranged: Boolean = false
    ): Probe? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(Urls.encodedRequest(url)).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            connection.instanceFollowRedirects = true
            if (!userAgent.isNullOrEmpty()) connection.setRequestProperty("User-Agent", userAgent)
            if (!cookie.isNullOrEmpty()) connection.setRequestProperty("Cookie", cookie)
            if (ranged) {
                connection.setRequestProperty("Range", "bytes=0-0")
            }
            connection.connect()
            val length = connection.getHeaderField("Content-Range")
                ?.substringAfterLast('/', "")
                ?.trim()
                ?.toLongOrNull()
                ?: connection.contentLengthLong
            Probe(true, if (length > 0) length else 0, connection.contentType)
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Runs inside the page. It records the addresses a player asks for and the
     * media and links already on the page, so the browser can offer them.
     */
    val SNIFFER_JS: String = """
        (function () {
          window.__babLinks = window.__babLinks || [];
          function add(u) {
            try {
              if (!u) { return; }
              u = String(u);
              if (u.indexOf('blob:') === 0 || u.indexOf('data:') === 0) { return; }
              if (window.__babLinks.indexOf(u) < 0) { window.__babLinks.push(u); }
            } catch (e) {}
          }
          if (!window.__babHooked) {
            window.__babHooked = true;
            try {
              var open = XMLHttpRequest.prototype.open;
              XMLHttpRequest.prototype.open = function (m, u) { add(u); return open.apply(this, arguments); };
            } catch (e) {}
            try {
              if (window.fetch) {
                var realFetch = window.fetch;
                window.fetch = function (input) {
                  try { add(typeof input === 'string' ? input : (input && input.url)); } catch (e) {}
                  return realFetch.apply(this, arguments);
                };
              }
            } catch (e) {}
          }
          function scan() {
            try {
              var media = document.querySelectorAll('video, audio, source');
              for (var i = 0; i < media.length; i++) {
                add(media[i].currentSrc || media[i].src);
                var sources = media[i].querySelectorAll('source');
                for (var j = 0; j < sources.length; j++) { add(sources[j].src); }
              }
              var links = document.querySelectorAll('a[href]');
              for (var k = 0; k < links.length; k++) { add(links[k].href); }
            } catch (e) {}
          }
          scan();
          try { document.addEventListener('DOMContentLoaded', scan); } catch (e) {}
          try { window.addEventListener('load', scan); } catch (e) {}
        })();
    """.trimIndent()

    /** Reads back what the page reported. */
    val COLLECT_JS: String = """
        (function () {
          try { return JSON.stringify(window.__babLinks || []); } catch (e) { return '[]'; }
        })();
    """.trimIndent()
}
