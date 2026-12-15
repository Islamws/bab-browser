package com.islamws.bab

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Network level ad and tracker blocking, matched here in Bab.
 *
 * The lists are third party files fetched when he updates them, never shipped
 * inside the app. Only the network part of the syntax is understood: a rule
 * that needs cosmetic filtering or a scriptlet is dropped rather than guessed
 * at, and anything Bab cannot read with confidence is skipped, because a rule
 * applied wrongly breaks a page.
 */
object Ads {

    private const val RULE_SEPARATOR = "\u0001"

    class Rule(
        val regex: Regex,
        val hostOnly: String?,
        val exception: Boolean,
        val types: Set<String>,
        val thirdParty: Boolean?,
        val domains: List<String>,
        val excludedDomains: List<String>
    )

    class Engine {
        private val hostRules = HashMap<String, MutableList<Rule>>()
        private val otherRules = ArrayList<Rule>()

        /** The lines this engine was built from, so it can be written back out. */
        val raw = ArrayList<String>()

        fun addLine(line: String) {
            val rule = parseLine(line) ?: return
            add(rule)
            raw.add(line.trim())
        }

        fun addAll(other: Engine) {
            other.raw.forEach { addLine(it) }
        }

        fun dump(): List<String> = raw

        fun add(rule: Rule) {
            val host = rule.hostOnly
            if (host != null && rule.types.isEmpty() && rule.thirdParty == null &&
                rule.domains.isEmpty() && rule.excludedDomains.isEmpty()
            ) {
                hostRules.getOrPut(host) { ArrayList() }.add(rule)
            } else {
                otherRules.add(rule)
            }
        }

        val size: Int get() = otherRules.size + hostRules.values.sumOf { it.size }

        /**
         * True when the request should be stopped. The page's own address is
         * never blocked, so a site can not be knocked out by a bad rule.
         */
        fun blocks(url: String, pageHost: String, type: String): Boolean {
            if (pageHost.isEmpty()) return false
            if (url.startsWith("data:") || url.startsWith("blob:")) return false
            val host = Urls.host(url)
            if (host.isNotEmpty() && host == pageHost) return false
            val thirdParty = host.isNotEmpty() && host != pageHost

            var blocked = false
            if (host.isNotEmpty()) {
                var probe = host
                while (true) {
                    hostRules[probe]?.forEach { rule ->
                        if (matches(rule, thirdParty, type, pageHost)) blocked = !rule.exception
                    }
                    val dot = probe.indexOf('.')
                    if (dot < 0) break
                    probe = probe.substring(dot + 1)
                }
            }
            otherRules.forEach { rule ->
                if (rule.regex.containsMatchIn(url) && matches(rule, thirdParty, type, pageHost)) {
                    blocked = !rule.exception
                }
            }
            return blocked
        }

        private fun matches(rule: Rule, thirdParty: Boolean, type: String, pageHost: String): Boolean {
            if (rule.types.isNotEmpty() && !rule.types.contains(type)) return false
            if (rule.thirdParty != null && rule.thirdParty != thirdParty) return false
            if (rule.domains.isNotEmpty() && rule.domains.none { pageHost == it || pageHost.endsWith(".$it") }) return false
            if (rule.excludedDomains.any { pageHost == it || pageHost.endsWith(".$it") }) return false
            return true
        }
    }

    /** Reads a list file and keeps only the rules Bab can apply safely. */
    fun parse(lines: Sequence<String>): Engine {
        val engine = Engine()
        lines.forEach { engine.addLine(it) }
        return engine
    }

    fun parseLine(raw: String): Rule? {
        var line = raw.trim()
        if (line.isEmpty()) return null
        if (line.startsWith("!") || line.startsWith("[") || line.startsWith("#")) return null
        if (line.contains("##") || line.contains("#@#") || line.contains("#?#") || line.contains("#$#")) return null

        var exception = false
        if (line.startsWith("@@")) {
            exception = true
            line = line.substring(2)
        }

        var pattern = line
        var options = ""
        val dollar = line.lastIndexOf('$')
        if (dollar > 0) {
            pattern = line.substring(0, dollar)
            options = line.substring(dollar + 1)
        }

        val types = LinkedHashSet<String>()
        var thirdParty: Boolean? = null
        val domains = ArrayList<String>()
        val excluded = ArrayList<String>()
        if (options.isNotEmpty()) {
            options.split(',').forEach { option ->
                val item = option.trim()
                when {
                    item == "third-party" -> thirdParty = true
                    item == "~third-party" -> thirdParty = false
                    item == "domain=" || item.startsWith("domain=") ->
                        item.removePrefix("domain=").split('|').forEach { domain ->
                            if (domain.startsWith("~")) excluded.add(domain.substring(1))
                            else if (domain.isNotEmpty()) domains.add(domain)
                        }
                    item in setOf("script", "image", "stylesheet", "object", "xmlhttprequest", "subdocument", "media", "font", "other", "websocket") ->
                        types.add(item)
                    item.startsWith("~") && item.substring(1) in setOf("script", "image", "stylesheet", "object", "xmlhttprequest", "subdocument", "media", "font", "other") ->
                        types.add(item.substring(1))
                    item == "popup" || item == "~popup" || item == "document" || item == "~document" -> Unit
                    else -> return null
                }
            }
        }
        if (pattern.isEmpty()) return null
        if (pattern.any { it.isWhitespace() }) return null

        val hostOnly = hostOnly(pattern)
        val regex = toRegex(pattern) ?: return null
        return Rule(regex, hostOnly, exception, types, thirdParty, domains, excluded)
    }

    /** A plain "||site^" rule can be matched by host name alone, which is fast. */
    private fun hostOnly(pattern: String): String? {
        if (!pattern.startsWith("||")) return null
        val body = pattern.substring(2).removeSuffix("^")
        if (body.isEmpty()) return null
        if (body.any { it == '*' || it == '/' || it == '^' || it == '|' }) return null
        return body.lowercase()
    }

    private fun toRegex(pattern: String): Regex? {
        val out = StringBuilder()
        var index = 0
        if (pattern.startsWith("||")) {
            out.append("^[a-z]+://([^/]+\\.)?")
            index = 2
        } else if (pattern.startsWith("|")) {
            out.append("^")
            index = 1
        }
        val endsWithPipe = pattern.endsWith("|")
        val end = if (endsWithPipe) pattern.length - 1 else pattern.length
        while (index < end) {
            when (val character = pattern[index]) {
                '*' -> out.append(".*")
                '^' -> out.append("([^a-z0-9._%-]|$)")
                else -> out.append(Regex.escape(character.toString()))
            }
            index++
        }
        if (endsWithPipe) out.append("$")
        return try {
            Regex(out.toString(), RegexOption.IGNORE_CASE)
        } catch (e: Exception) {
            null
        }
    }

    // --------------------------------------------------------------- the lists

    data class Source(
        val name: String,
        val url: String,
        val home: String,
        val what: String
    )

    val sources = listOf(
        Source(
            "EasyList",
            "https://easylist.to/easylist/easylist.txt",
            "https://easylist.to/",
            "The main advertising list. Its own header names its licence; Bab shows that line rather than a summary."
        ),
        Source(
            "EasyPrivacy",
            "https://easylist.to/easylist/easyprivacy.txt",
            "https://easylist.to/",
            "Trackers and analytics. Same terms as EasyList."
        ),
        Source(
            "Peter Lowe's list",
            "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext",
            "https://pgl.yoyo.org/adservers/",
            "A long running host list of advertising servers."
        )
    )

    private fun folder(ctx: android.content.Context): File {
        val dir = File(ctx.filesDir, "ads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun rulesFile(ctx: android.content.Context): File = File(folder(ctx), "rules.txt")

    /** What the app shows about the lists it is using. */
    fun notes(ctx: android.content.Context): List<String> {
        val file = File(folder(ctx), "notes.txt")
        if (!file.exists()) return emptyList()
        return try {
            file.readLines().filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Fetches every list, keeps the lines that say who made it and under what
     * terms, and compiles the rules into one file. Returns the rule count.
     */
    fun update(ctx: android.content.Context): Pair<Int, String> {
        val engine = Engine()
        val notes = ArrayList<String>()
        val failures = ArrayList<String>()
        sources.forEach { source ->
            val text = fetch(source.url)
            if (text == null) {
                failures.add(source.name)
                return@forEach
            }
            val lines = text.lines()
            val licence = lines.firstOrNull { it.startsWith("!") && (it.contains("Licence", true) || it.contains("License", true)) }
            notes.add("${source.name}  ·  ${source.home}")
            notes.add("  ${source.what}")
            notes.add("  ${licence ?: "The list itself does not state a licence line; see the address above."}")
            notes.add("  Last modified: " + (lines.firstOrNull { it.startsWith("!") && it.contains("Last modified", true) }
                ?.removePrefix("!")?.trim() ?: "not stated"))
            engine.addAll(parse(lines.asSequence()))
        }
        val rules = rulesFile(ctx)
        rules.bufferedWriter().use { writer ->
            engine.dump().forEach { writer.write(it + "\n") }
        }
        File(folder(ctx), "notes.txt").bufferedWriter().use { writer ->
            notes.forEach { writer.write(it + "\n") }
        }
        val message = if (failures.isEmpty()) "Lists updated" else "Could not fetch: " + failures.joinToString(", ")
        return engine.size to message
    }

    fun load(ctx: android.content.Context): Engine {
        val file = rulesFile(ctx)
        if (!file.exists()) return Engine()
        return try {
            parse(file.useLines { it })
        } catch (e: Exception) {
            Engine()
        }
    }

    private fun fetch(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Bab/1.0 (ad list update)")
            }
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
}
