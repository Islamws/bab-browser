package com.islamws.bab

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * A fresh address from the page that handed the last one out.
 *
 * A download page usually mints its link when the page loads, and a form on it
 * asks for a new one. When a job is refused with a signed address, asking the
 * page once more is what a browser reloading the page would do. This never
 * tries to hide the client or to get past a paywall: it fetches the page the way
 * the browser did, submits the form the page offers, and takes the address that
 * comes back if it answers as a file.
 */
object Relink {

    private const val LIMIT_MS = 6000

    /**
     * The first fresh address that answers with a real file, or null when the
     * page offers nothing better than what failed.
     */
    /** An address that was minted, and a plain account of how. */
    class Minted(val url: String?, val note: String)

    fun fresh(page: String?, failing: String, agent: String, cookie: String?): Minted {
        val from = page?.takeIf { it.isNotBlank() } ?: originOf(failing)
            ?: return Minted(null, "no page to ask for a fresh address")
        val html = LinkSniffer.fetchText(from, agent, cookie)
            ?: return Minted(null, "the page " + from + " did not load")
        val found = forms(html, from)
        if (found.isEmpty()) return Minted(null, "the page " + from + " offered no form to mint one")

        val candidates = ArrayList<String>()
        var said = ""
        for (form in found) {
            val answer = submit(form, from, agent, cookie)
            if (answer == null) {
                if (said.isEmpty()) said = "the form answered " + (lastCode ?: "nothing")
                continue
            }
            if (said.isEmpty()) said = "the form answered " + (lastCode ?: "ok") + " and named an address"
            candidates.add(answer)
        }
        candidates.addAll(links(html, from))

        for (candidate in candidates.distinct().take(8)) {
            if (candidate == failing) continue
            if (!LinkSniffer.isDownloadable(candidate)) continue
            val probe = LinkSniffer.probe(candidate, agent, cookie)
            if (probe.ok && probe.size > 0 && LinkSniffer.confirmed(probe, probe.mime)) {
                return Minted(candidate, said + ", which answers as a file")
            }
        }
        return Minted(null, if (said.isEmpty()) "no address on the page answered as a file" else said + ", but no address answered as a file")
    }

    /** The last answer the form gave, for the card. */
    @Volatile
    private var lastCode: String? = null

    private fun originOf(url: String): String? {
        val scheme = url.substringBefore("://", "")
        if (scheme.isEmpty()) return null
        val host = url.substringAfter("://").substringBefore('/')
        if (host.isEmpty()) return null
        return scheme + "://" + host + "/"
    }

    private class Form(val action: String, val post: Boolean, val fields: List<Pair<String, String>>)

    /** The forms on a page, with their hidden fields, which is where a token lives. */
    private fun forms(html: String, base: String): List<Form> {
        val out = ArrayList<Form>()
        val formPattern = Regex("<form[^>]*>", RegexOption.IGNORE_CASE)
        formPattern.findAll(html).forEach { match ->
            val tag = match.value
            val action = attribute(tag, "action") ?: base
            val method = (attribute(tag, "method") ?: "get").lowercase()
            val body = html.substring(match.range.last + 1).substringBefore("</form>", "")
            val fields = ArrayList<Pair<String, String>>()
            Regex("<input[^>]*>", RegexOption.IGNORE_CASE).findAll(body).forEach { input ->
                val name = attribute(input.value, "name") ?: return@forEach
                val value = attribute(input.value, "value") ?: ""
                fields.add(name to value)
            }
            out.add(Form(LinkSniffer.resolveAgainst(base, action), method == "post", fields))
        }
        return out
    }

    private fun attribute(tag: String, name: String): String? {
        val match = Regex(name + "\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)
        return match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Submits one form and answers with the address it leads to, if any. */
    private fun submit(form: Form, base: String, agent: String, cookie: String?): String? {
        var connection: HttpURLConnection? = null
        return try {
            val query = form.fields.joinToString("&") { (name, value) ->
                URLEncoder.encode(name, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
            }
            val target = if (form.post) form.action else form.action + (if (form.action.contains('?')) "&" else "?") + query
            connection = URL(Urls.encodedRequest(target)).openConnection() as HttpURLConnection
            connection.requestMethod = if (form.post) "POST" else "GET"
            connection.connectTimeout = LIMIT_MS
            connection.readTimeout = LIMIT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", agent)
            connection.setRequestProperty("Referer", base)
            connection.setRequestProperty("Accept", "*/*")
            if (!cookie.isNullOrEmpty()) connection.setRequestProperty("Cookie", cookie)
            if (form.post) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.outputStream.use { it.write(query.toByteArray()) }
            }
            connection.connect()
            lastCode = connection.responseCode.toString()
            if (connection.responseCode !in 200..399) return null
            // A form that redirects straight to the file is the common case.
            val landed = connection.url?.toString()
            if (landed != null && landed != target && LinkSniffer.isDownloadable(landed)) return landed
            // Only the start of it: a form that answers with the file itself
            // must not be pulled into memory to look for a link in it.
            val body = try {
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    val out = StringBuilder()
                    var total = 0
                    while (total < 8192) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.append(String(buffer, 0, read, Charsets.UTF_8))
                        total += read
                    }
                    out.toString()
                }
            } catch (e: Exception) {
                ""
            }
            links(body, landed ?: form.action).firstOrNull()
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

    /** Addresses on a page that look like the file itself. */
    private fun links(html: String, base: String): List<String> {
        val out = ArrayList<String>()
        Regex("(https?:)?//[^\"'<>\\s]+", RegexOption.IGNORE_CASE).findAll(html).forEach { match ->
            val raw = match.value
            val full = LinkSniffer.resolveAgainst(base, raw)
            if (LinkSniffer.isDownloadable(full)) out.add(full)
        }
        Regex("(href|src|data-[a-z]+)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).findAll(html).forEach { match ->
            val full = LinkSniffer.resolveAgainst(base, match.groupValues[2])
            if (LinkSniffer.isDownloadable(full)) out.add(full)
        }
        return out
    }
}
