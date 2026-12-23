package com.islamws.bab

import java.net.HttpURLConnection
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

/**
 * What the search engine would suggest for what he has typed so far, the way
 * Google's own box does: asked as he types, shown as soon as it answers, and
 * dropped when he has typed on since.
 */
object SearchSuggest {

    private const val MOST = 6

    /** One worker: a newer word waits behind at most one older question. */
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "bab-suggest").apply { isDaemon = true } }

    /** Recent answers, so going back a letter is instant. */
    private val cache = object : LinkedHashMap<String, List<String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 60
    }

    /** The engine's suggestion address for [query]; all three answer the same OpenSearch shape. */
    fun address(query: String, engine: Int, language: String = Locale.getDefault().language): String {
        val q = URLEncoder.encode(query, "UTF-8")
        val hl = URLEncoder.encode(language.ifBlank { "en" }, "UTF-8")
        return when (engine) {
            Prefs.ENGINE_DUCK -> "https://duckduckgo.com/ac/?q=$q&type=list&kl=wt-wt"
            Prefs.ENGINE_BING -> "https://api.bing.com/osjson.aspx?query=$q&language=$hl"
            else -> "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=$hl&q=$q"
        }
    }

    /** `["what he typed", ["one", "two", ...]]` to the suggestions, without repeats or what he typed. */
    fun parse(body: String, typed: String): List<String> {
        val top = MiniJson.list(MiniJson.parse(body.trim()))
        if (top.size < 2) return emptyList()
        val typedKey = typed.trim().lowercase()
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (item in MiniJson.list(top[1])) {
            val text = MiniJson.text(item)?.trim().orEmpty()
            if (text.isEmpty()) continue
            val key = text.lowercase()
            if (key == typedKey || !seen.add(key)) continue
            out.add(text)
            if (out.size >= MOST) break
        }
        return out
    }

    /** The answer from memory, if he asked for this a moment ago. */
    fun cached(query: String, engine: Int): List<String>? = synchronized(cache) { cache["$engine|$query"] }

    /** Asks in the background; [answer] runs on the worker thread with the list, possibly empty. */
    fun ask(query: String, engine: Int, answer: (List<String>) -> Unit) {
        worker.execute {
            val key = "$engine|$query"
            synchronized(cache) { cache[key] }?.let {
                answer(it)
                return@execute
            }
            var found = emptyList<String>()
            var connection: HttpURLConnection? = null
            try {
                connection = Net.open(address(query, engine))
                connection.connectTimeout = 3000
                connection.readTimeout = 3000
                connection.setRequestProperty("Accept", "application/json, text/javascript, */*")
                if (connection.responseCode in 200..299) {
                    val charset = Regex("charset=([^;\\s]+)", RegexOption.IGNORE_CASE)
                        .find(connection.contentType.orEmpty())?.groupValues?.get(1)
                    val bytes = connection.inputStream.use { it.readBytes() }
                    val text = try {
                        String(bytes, charset(charset ?: "UTF-8"))
                    } catch (e: Throwable) {
                        String(bytes, Charsets.UTF_8)
                    }
                    found = parse(text, query)
                    synchronized(cache) { cache[key] = found }
                }
            } catch (e: Throwable) {
                // No network or a slow answer: the history and the search row are still there.
            } finally {
                try {
                    connection?.disconnect()
                } catch (e: Throwable) {
                }
            }
            answer(found)
        }
    }
}
