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
        val excludedDomains: List<String>,
        /** A word the address must contain for this rule to match, if there is one. */
        val token: String? = null,
        /** Only for windows a page opens ($popup), never for what a page loads. */
        val popupOnly: Boolean = false
    )

    // ------------------------------------------------------------- the count

    /** The running total of what the shield has stopped, kept across launches. */
    private val blocked = java.util.concurrent.atomic.AtomicLong(-1)

    /** What it stopped on each site since Bab started, for the shield sheet. */
    private val blockedOnHost = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()

    fun blockedSoFar(): Long {
        val now = blocked.get()
        if (now >= 0) return now
        val kept = Prefs.adsBlockedTotal
        blocked.compareAndSet(-1, kept)
        return blocked.get()
    }

    /** One request stopped: the site's count and the running total both move. */
    fun noteBlocked(host: String) {
        blockedSoFar()
        blocked.incrementAndGet()
        if (host.isNotEmpty()) {
            blockedOnHost.computeIfAbsent(host) { java.util.concurrent.atomic.AtomicInteger(0) }.incrementAndGet()
        }
        AdStats.note(host)
    }

    /** What was stopped on this site since Bab started. */
    fun blockedOn(host: String): Int = blockedOnHost[host]?.get() ?: 0

    /** What kind of thing a request is, from what it says it accepts. */
    fun kindOf(accept: String?): String {
        val said = (accept ?: "").lowercase()
        return when {
            said.contains("image/") -> "image"
            said.contains("text/css") -> "stylesheet"
            said.contains("javascript") -> "script"
            said.contains("text/html") -> "subdocument"
            said.contains("video/") || said.contains("audio/") -> "media"
            said.contains("font") -> "font"
            else -> "xmlhttprequest"
        }
    }

    /** The words an address is made of, the same way a rule's token is cut. */
    fun tokensOf(url: String): Set<String> {
        val out = HashSet<String>()
        val lower = url.lowercase()
        var startAt = -1
        for (i in 0..lower.length) {
            val c = if (i < lower.length) lower[i] else ' '
            val word = (c in 'a'..'z') || (c in '0'..'9') || c == '%'
            if (word && startAt < 0) startAt = i
            if (!word && startAt >= 0) {
                out.add(lower.substring(startAt, i))
                startAt = -1
            }
        }
        return out
    }

    /**
     * The engine that decides in place of [Engine.blocks]' own rules:
     * adblock-rust, set by [RustAds] while he has it on. Null: Bab's own.
     */
    @Volatile
    var native: ((url: String, page: String, kind: String) -> Boolean)? = null

    class Engine {
        private val hostRules = HashMap<String, MutableList<Rule>>()
        private val tokenRules = HashMap<String, MutableList<Rule>>()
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
            if (host != null && rule.types.isEmpty() && rule.thirdParty == null && !rule.popupOnly &&
                rule.domains.isEmpty() && rule.excludedDomains.isEmpty()
            ) {
                hostRules.getOrPut(host) { ArrayList() }.add(rule)
            } else if (rule.token != null) {
                tokenRules.getOrPut(rule.token) { ArrayList() }.add(rule)
            } else {
                otherRules.add(rule)
            }
        }

        val size: Int
            get() = otherRules.size + hostRules.values.sumOf { it.size } + tokenRules.values.sumOf { it.size }

        /**
         * Every rule that could match this address: the ones for its host and
         * the domains above it, the ones whose word appears in it, and the few
         * that have no word to be found by.
         */
        private fun candidates(url: String, host: String, block: (Rule) -> Unit) {
            if (host.isNotEmpty()) {
                var probe = host
                while (true) {
                    hostRules[probe]?.forEach(block)
                    val dot = probe.indexOf('.')
                    if (dot < 0) break
                    probe = probe.substring(dot + 1)
                }
            }
            tokensOf(url).forEach { word -> tokenRules[word]?.forEach(block) }
            otherRules.forEach(block)
        }

        /**
         * True when the request should be stopped. The page's own address is
         * never blocked, so a site can not be knocked out by a bad rule. An
         * exception that matches always wins over a rule that blocks.
         */
        fun blocks(url: String, pageHost: String, type: String): Boolean {
            if (pageHost.isEmpty()) return false
            if (url.startsWith("data:") || url.startsWith("blob:")) return false
            val host = Urls.host(url)
            if (host.isNotEmpty() && host == pageHost) return false
            // adblock-rust, when he turned it on and it is built: it decides
            // instead, after the same guards above.
            native?.let { engine ->
                try {
                    return engine(url, "https://$pageHost/", type)
                } catch (e: Throwable) {
                    // Fall through to Bab's own engine.
                }
            }
            val thirdParty = host.isNotEmpty() && host != pageHost
            var blocked = false
            var allowed = false
            candidates(url, host) { rule ->
                if (allowed || rule.popupOnly) return@candidates
                // Once something blocks, only exceptions are worth testing.
                if (blocked && !rule.exception) return@candidates
                if (!rule.regex.containsMatchIn(url)) return@candidates
                if (!matches(rule, thirdParty, type, pageHost)) return@candidates
                if (rule.exception) allowed = true else blocked = true
            }
            return blocked && !allowed
        }

        /**
         * True when a window the page opens, or a jump of the whole tab to
         * another site, goes to an advertising address: a $popup rule names
         * it, or its host is a known advertising server.
         */
        fun blocksPopup(url: String, pageHost: String): Boolean {
            if (!url.startsWith("http")) return false
            val host = Urls.host(url)
            if (host.isEmpty() || host == pageHost) return false
            var blocked = false
            var allowed = false
            candidates(url, host) { rule ->
                if (allowed) return@candidates
                val applies = rule.popupOnly || (rule.hostOnly != null && rule.types.isEmpty() && rule.domains.isEmpty())
                if (!applies) return@candidates
                if (!rule.regex.containsMatchIn(url)) return@candidates
                if (rule.domains.isNotEmpty() && rule.domains.none { pageHost == it || pageHost.endsWith(".$it") }) return@candidates
                if (rule.excludedDomains.any { pageHost == it || pageHost.endsWith(".$it") }) return@candidates
                if (rule.exception) allowed = true else blocked = true
            }
            return blocked && !allowed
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
        var popup = false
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
                    item == "popup" -> popup = true
                    item == "~popup" || item == "document" || item == "~document" -> Unit
                    // Cosmetic switches; read by the cosmetic part, nothing to block here.
                    item == "generichide" || item == "elemhide" || item == "ghide" || item == "ehide" -> return null
                    else -> return null
                }
            }
        }
        if (pattern.isEmpty()) return null
        if (pattern.any { it.isWhitespace() }) return null

        val hostOnly = hostOnly(pattern)
        val regex = toRegex(pattern) ?: return null
        // A rule that names other kinds as well as popup is kept for those
        // kinds; one that names only popup applies to windows alone.
        val popupOnly = popup && types.isEmpty()
        return Rule(regex, hostOnly, exception, types, thirdParty, domains, excluded, tokenOf(pattern), popupOnly)
    }

    /**
     * The longest word in a pattern that any address it matches must contain
     * whole. A word next to a `*`, or at an unanchored end, may be part of a
     * longer word in the address, so it does not count.
     */
    fun tokenOf(pattern: String): String? {
        var body = pattern.lowercase()
        var leftAnchored = false
        if (body.startsWith("||")) {
            body = body.substring(2)
            leftAnchored = true
        } else if (body.startsWith("|")) {
            body = body.substring(1)
            leftAnchored = true
        }
        var rightAnchored = false
        if (body.endsWith("|")) {
            body = body.substring(0, body.length - 1)
            rightAnchored = true
        }
        if (body.startsWith("/") && body.endsWith("/") && body.length > 2) return null
        var best: String? = null
        var i = 0
        while (i < body.length) {
            val c = body[i]
            val word = (c in 'a'..'z') || (c in '0'..'9') || c == '%'
            if (!word) {
                i++
                continue
            }
            var j = i
            while (j < body.length) {
                val d = body[j]
                if (!((d in 'a'..'z') || (d in '0'..'9') || d == '%')) break
                j++
            }
            val before = if (i == 0) (if (leftAnchored) '|' else '*') else body[i - 1]
            val after = if (j == body.length) (if (rightAnchored) '|' else '*') else body[j]
            val candidate = body.substring(i, j)
            if (before != '*' && after != '*' && candidate.length >= 3 &&
                (best == null || candidate.length > best.length)
            ) {
                best = candidate
            }
            i = j
        }
        return best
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
        ),
        Source(
            "Liste AR",
            "https://easylist-downloads.adblockplus.org/Liste_AR.txt",
            "https://github.com/easylist/listear",
            "Ads on Arabic sites, made to go with EasyList."
        )
    )

    /** Lists he can add; none is used until he turns it on. */
    val extraSources = listOf(
        Source(
            "Cookie notices",
            "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt",
            "https://easylist.to/",
            "Hides the \"we use cookies\" banners. From the EasyList authors."
        ),
        Source(
            "Annoyances",
            "https://secure.fanboy.co.nz/fanboy-annoyance.txt",
            "https://easylist.to/",
            "Social buttons, newsletter boxes and chat bubbles. From the EasyList authors."
        )
    )

    /** The lists in use: the four, and the extras he turned on. */
    fun activeSources(extra: Set<String> = Prefs.adsExtraLists): List<Source> =
        sources + extraSources.filter { it.name in extra }

    /** True while a fetch is running, so two never run at once. */
    private val updating = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Whether the lists should be fetched by themselves now: blocking on,
     * the lists older than he chose (or missing), the last try at least six
     * hours ago (a failed fetch is not tried again on every visit), and
     * Wi-Fi when he asked for Wi-Fi only.
     */
    fun dueForUpdate(
        now: Long, updatedAt: Long, triedAt: Long, everyDays: Int,
        haveRules: Boolean, enabled: Boolean, wifiOnly: Boolean, onWifi: Boolean
    ): Boolean {
        if (!enabled) return false
        if (now - triedAt < 6L * 60 * 60 * 1000 && haveRules) return false
        if (wifiOnly && !onWifi) return false
        if (!haveRules) return true
        if (everyDays <= 0) return false
        return now - updatedAt > everyDays * 24L * 60 * 60 * 1000
    }

    fun onWifi(ctx: android.content.Context): Boolean = try {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps != null && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
    } catch (e: Exception) {
        false
    }

    fun due(ctx: android.content.Context): Boolean = dueForUpdate(
        System.currentTimeMillis(), Prefs.adsUpdatedAt, Prefs.adsTriedAt, Prefs.adsUpdateDays,
        rulesFile(ctx).exists(), Prefs.adsEnabled, Prefs.adsUpdateWifiOnly,
        !Prefs.adsUpdateWifiOnly || onWifi(ctx)
    )

    private fun folder(ctx: android.content.Context): File {
        val dir = File(ctx.filesDir, "ads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun rulesFile(ctx: android.content.Context): File = File(folder(ctx), "rules.txt")

    fun cosmeticFile(ctx: android.content.Context): File = File(folder(ctx), "cosmetic.txt")

    /**
     * Every blocking line of the lists, as fetched - the ones Bab's own
     * parser leaves out too - for adblock-rust ([RustAds]) to read.
     */
    fun networkFile(ctx: android.content.Context): File = File(folder(ctx), "network.txt")

    /** A line adblock-rust's blocking part would read: not a comment, not a hiding rule. */
    fun isNetworkLine(raw: String): Boolean {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return false
        return !(line.contains("##") || line.contains("#@#") || line.contains("#?#") || line.contains("#$#") || line.contains("#%#"))
    }

    /** Goes up every time the lists are fetched again, so open tabs pick them up. */
    @Volatile
    var revision: Int = 0
        private set

    @Volatile
    private var sharedEngine: Engine? = null

    @Volatile
    private var sharedCosmetic: Cosmetic? = null

    /** The blocking rules, read once and shared by every tab. */
    fun engine(ctx: android.content.Context): Engine {
        sharedEngine?.let { return it }
        synchronized(this) {
            sharedEngine?.let { return it }
            val loaded = load(ctx)
            sharedEngine = loaded
            return loaded
        }
    }

    /** The hiding rules, read once and shared by every tab. */
    fun cosmetic(ctx: android.content.Context): Cosmetic {
        sharedCosmetic?.let { return it }
        synchronized(this) {
            sharedCosmetic?.let { return it }
            val file = cosmeticFile(ctx)
            val loaded = try {
                if (file.exists()) file.useLines { Cosmetic.parse(it) } else Cosmetic()
            } catch (e: Exception) {
                Cosmetic()
            }
            sharedCosmetic = loaded
            return loaded
        }
    }

    /** The hiding rules if they have been read already; never reads on the caller's thread. */
    fun cosmeticIfLoaded(): Cosmetic? = sharedCosmetic

        /** True when the lists have never been fetched or are more than a week old. */
    fun stale(): Boolean {
        val days = Prefs.adsUpdateDays
        if (days <= 0) return Prefs.adsUpdatedAt == 0L
        return System.currentTimeMillis() - Prefs.adsUpdatedAt > days * 24L * 60 * 60 * 1000
    }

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
        if (!updating.compareAndSet(false, true)) return engine(ctx).size to "The lists are being fetched"
        try {
            Prefs.adsTriedAt = System.currentTimeMillis()
            return fetchAll(ctx)
        } finally {
            updating.set(false)
        }
    }

    private fun fetchAll(ctx: android.content.Context): Pair<Int, String> {
        val sources = activeSources()
        val engine = Engine()
        val cosmetic = Cosmetic()
        val notes = ArrayList<String>()
        val network = StringBuilder()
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
            lines.forEach { line ->
                engine.addLine(line)
                cosmetic.addLine(line)
                if (isNetworkLine(line)) network.append(line.trim()).append('\n')
            }
        }
        // A fetch where every list failed keeps what was there before.
        if (failures.size == sources.size) return engine(ctx).size to "Could not fetch any list"
        val rules = rulesFile(ctx)
        rules.bufferedWriter().use { writer ->
            engine.dump().forEach { writer.write(it + "\n") }
        }
        networkFile(ctx).writeText(network.toString())
        cosmeticFile(ctx).bufferedWriter().use { writer ->
            cosmetic.raw.forEach { writer.write(it + "\n") }
        }
        File(folder(ctx), "notes.txt").bufferedWriter().use { writer ->
            notes.forEach { writer.write(it + "\n") }
        }
        synchronized(this) {
            sharedEngine = engine
            sharedCosmetic = cosmetic
            revision++
        }
        Prefs.adsUpdatedAt = System.currentTimeMillis()
        if (Prefs.adsRustEngine) RustAds.refresh(ctx)
        val message = if (failures.isEmpty()) "Lists updated" else "Could not fetch: " + failures.joinToString(", ")
        return (engine.size + cosmetic.size) to message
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
