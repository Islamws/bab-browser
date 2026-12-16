package com.islamws.bab

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Extensions: small scripts he installs that run inside the pages they name.
 *
 * They are written in the same shape as the user scripts other browsers take
 * (a `// ==UserScript==` header with @name, @match, @include, @exclude,
 * @run-at, @require), so a script from a user script site installs as it is.
 * A script runs only in the top page of a site it matches, never inside a
 * frame, and only while it is switched on. Private tabs never run any.
 *
 * Everything is kept in one small file in the app's own storage.
 */
object Extensions {

    private const val FILE = "extensions.json"

    /** The most a script, or one @require it pulls in, may weigh. */
    const val MAX_BYTES = 2 * 1024 * 1024

    const val RUN_START = "document-start"
    const val RUN_END = "document-end"
    const val RUN_IDLE = "document-idle"

    /** What a script may ask for and still work in Bab. */
    private val SUPPORTED_GRANTS = setOf(
        "none", "unsafeWindow", "window.close", "window.focus",
        "GM_info", "GM_addStyle", "GM_getValue", "GM_setValue", "GM_deleteValue",
        "GM_listValues", "GM_log", "GM_openInTab", "GM_setClipboard",
        "GM.info", "GM.addStyle", "GM.getValue", "GM.setValue", "GM.deleteValue",
        "GM.listValues", "GM.openInTab", "GM.setClipboard"
    )

    data class Meta(
        val name: String,
        val namespace: String,
        val description: String,
        val version: String,
        val matches: List<String>,
        val includes: List<String>,
        val excludes: List<String>,
        val runAt: String,
        val grants: List<String>,
        val requires: List<String>
    ) {
        /** Grants Bab cannot give; a script that needs one may not work. */
        val missingGrants: List<String>
            get() = grants.filter { it !in SUPPORTED_GRANTS }

        /** True when the script names no site at all, so it runs on every one. */
        val everySite: Boolean
            get() = matches.isEmpty() && includes.isEmpty()
    }

    data class Extension(
        val id: String,
        val code: String,
        val enabled: Boolean,
        val source: String,
        val requireCode: String,
        val added: Long
    ) {
        val meta: Meta by lazy { parse(code) }
    }

    // ---- Reading the header -------------------------------------------------

    /** Reads the `// ==UserScript==` header. A script without one gets defaults. */
    fun parse(code: String): Meta {
        var name = ""
        var namespace = ""
        var description = ""
        var version = ""
        var runAt = RUN_END
        val matches = ArrayList<String>()
        val includes = ArrayList<String>()
        val excludes = ArrayList<String>()
        val grants = ArrayList<String>()
        val requires = ArrayList<String>()
        var inside = false
        for (raw in code.lineSequence()) {
            val line = raw.trim()
            if (!inside) {
                if (line.matches(Regex("^//\\s*==UserScript==\\s*$"))) inside = true
                continue
            }
            if (line.matches(Regex("^//\\s*==/UserScript==\\s*$"))) break
            val found = Regex("^//\\s*@([\\w:.-]+)(?:\\s+(.*))?$").find(line) ?: continue
            val key = found.groupValues[1]
            val value = found.groupValues[2].trim()
            // A localised name or description (@name:ar) is used only when there
            // is no plain one.
            when (key.substringBefore(':')) {
                "name" -> if (!key.contains(':') || name.isEmpty()) name = value
                "namespace" -> namespace = value
                "description" -> if (!key.contains(':') || description.isEmpty()) description = value
                "version" -> version = value
                "match" -> if (value.isNotEmpty()) matches.add(value)
                "include" -> if (value.isNotEmpty()) includes.add(value)
                "exclude", "exclude-match" -> if (value.isNotEmpty()) excludes.add(value)
                "run-at" -> runAt = when (value) {
                    RUN_START, "document-body" -> RUN_START
                    RUN_IDLE -> RUN_IDLE
                    else -> RUN_END
                }
                "grant" -> if (value.isNotEmpty()) grants.add(value)
                "require" -> if (value.isNotEmpty()) requires.add(value)
            }
        }
        return Meta(
            name = name.ifEmpty { "Untitled extension" },
            namespace = namespace,
            description = description,
            version = version,
            matches = matches,
            includes = includes,
            excludes = excludes,
            runAt = runAt,
            grants = grants,
            requires = requires
        )
    }

    // ---- Which pages a script runs on ----------------------------------------

    private fun escape(text: String): String {
        val out = StringBuilder()
        for (c in text) {
            if ("\\^$.|?*+()[]{}/".indexOf(c) >= 0) out.append('\\')
            out.append(c)
        }
        return out.toString()
    }

    private fun glob(text: String): String =
        text.split('*').joinToString(".*") { escape(it) }

    /**
     * A @match pattern as a regular expression that reads the same in Kotlin
     * and in JavaScript, or null when the pattern is not a valid one.
     * A pattern of any scheme, host `*.example.com` and any path matches
     * example.com and its subdomains on http and https; `<all_urls>` matches
     * every web page.
     */
    fun matchPatternRegex(pattern: String): String? {
        val p = pattern.trim()
        if (p == "<all_urls>") return "^https?://.*$"
        val schemeEnd = p.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = p.substring(0, schemeEnd)
        val rest = p.substring(schemeEnd + 3)
        val slash = rest.indexOf('/')
        val host = if (slash < 0) rest else rest.substring(0, slash)
        val path = if (slash < 0) "/*" else rest.substring(slash)
        val schemeRe = when (scheme) {
            "*" -> "https?"
            "http", "https", "file" -> scheme
            else -> return null
        }
        val hostRe = when {
            host == "*" -> "[^/]*"
            host.startsWith("*.") -> "(?:[^/]*\\.)?" + escape(host.substring(2)) + "(?::\\d+)?"
            host.contains('*') -> return null
            else -> escape(host) + "(?::\\d+)?"
        }
        return "^" + schemeRe + "://" + hostRe + glob(path) + "$"
    }

    /**
     * An @include or @exclude rule as a regular expression: `/…/` is taken as
     * one already, anything else is a glob where `*` stands for anything.
     */
    fun includeRegex(rule: String): String? {
        val r = rule.trim()
        if (r.isEmpty()) return null
        if (r == "*") return "^.*$"
        if (r.length > 2 && r.startsWith("/") && r.endsWith("/")) {
            val body = r.substring(1, r.length - 1)
            return if (compiles(body)) body else null
        }
        return "^" + glob(r) + "$"
    }

    private fun compiles(re: String): Boolean = try {
        Regex(re)
        true
    } catch (e: Throwable) {
        false
    }

    private fun anyMatches(rules: List<String>, url: String, toRegex: (String) -> String?): Boolean =
        rules.any { rule ->
            val re = toRegex(rule) ?: return@any false
            try {
                Regex(re, RegexOption.IGNORE_CASE).containsMatchIn(url)
            } catch (e: Throwable) {
                false
            }
        }

    /** True when the script should run on this address. Only web pages qualify. */
    fun runsOn(meta: Meta, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val included = meta.everySite ||
            anyMatches(meta.matches, url, ::matchPatternRegex) ||
            anyMatches(meta.includes, url, ::includeRegex)
        if (!included) return false
        val excluded = anyMatches(meta.excludes, url) { rule ->
            if (rule.contains("://") && !rule.startsWith("/")) matchPatternRegex(rule) ?: includeRegex(rule)
            else includeRegex(rule)
        }
        return !excluded
    }

    /** The sites a script names, put plainly for the list. */
    fun sitesLabel(meta: Meta): String {
        if (meta.everySite) return "Every site"
        val all = (meta.matches + meta.includes).map { rule ->
            when {
                rule == "<all_urls>" || rule == "*" || rule == "*://*/*" -> "Every site"
                else -> rule.substringAfter("://").substringBefore('/').removePrefix("*.").ifEmpty { rule }
            }
        }.distinct()
        if ("Every site" in all) return "Every site"
        return if (all.size <= 3) all.joinToString(", ") else all.take(3).joinToString(", ") + " +" + (all.size - 3)
    }

    // ---- The code that goes into a page -------------------------------------

    private fun jsString(text: String): String = JSONObject.quote(text)

    /**
     * One script wrapped for a page: it runs once per page, with the small
     * GM_ helpers it may ask for, and an error in it stays in it.
     * Values a script keeps (GM_setValue) live in the site's own storage,
     * under a name that belongs to that script.
     */
    fun wrap(ext: Extension): String {
        val meta = ext.meta
        val id = jsString(ext.id)
        val label = jsString(meta.name)
        val info = JSONObject()
            .put("scriptHandler", "Bab")
            .put("version", BuildConfig.VERSION_NAME)
            .put(
                "script",
                JSONObject()
                    .put("name", meta.name)
                    .put("namespace", meta.namespace)
                    .put("description", meta.description)
                    .put("version", meta.version)
            )
            .toString()
        return """
(function () {
  var __bab = window.__babExt || (window.__babExt = {});
  if (__bab[$id]) { return; }
  __bab[$id] = true;
  var __key = 'bab.ext.' + $id + '.';
  var GM_info = $info;
  var unsafeWindow = window;
  function GM_getValue(k, d) {
    try { var v = localStorage.getItem(__key + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; }
  }
  function GM_setValue(k, v) { try { localStorage.setItem(__key + k, JSON.stringify(v)); } catch (e) {} }
  function GM_deleteValue(k) { try { localStorage.removeItem(__key + k); } catch (e) {} }
  function GM_listValues() {
    var out = [];
    try {
      for (var i = 0; i < localStorage.length; i++) {
        var k = localStorage.key(i);
        if (k && k.indexOf(__key) === 0) { out.push(k.substring(__key.length)); }
      }
    } catch (e) {}
    return out;
  }
  function GM_addStyle(css) {
    var s = document.createElement('style');
    s.textContent = css;
    (document.head || document.documentElement).appendChild(s);
    return s;
  }
  function GM_log() { try { console.log.apply(console, arguments); } catch (e) {} }
  function GM_openInTab(u) { try { window.open(u, '_blank'); } catch (e) {} }
  function GM_setClipboard(t) { try { navigator.clipboard.writeText(String(t)); } catch (e) {} }
  var GM = {
    info: GM_info,
    getValue: function (k, d) { return Promise.resolve(GM_getValue(k, d)); },
    setValue: function (k, v) { GM_setValue(k, v); return Promise.resolve(); },
    deleteValue: function (k) { GM_deleteValue(k); return Promise.resolve(); },
    listValues: function () { return Promise.resolve(GM_listValues()); },
    addStyle: function (c) { return Promise.resolve(GM_addStyle(c)); },
    openInTab: GM_openInTab,
    setClipboard: function (t) { GM_setClipboard(t); return Promise.resolve(); }
  };
  try {
${ext.requireCode}
${ext.code}
  } catch (e) {
    try { console.error('[Bab extension] ' + $label, e); } catch (ignored) {}
  }
})();
""".trimStart()
    }

    /** Everything that should run on this address at the given moment, as one script. */
    fun scriptFor(list: List<Extension>, url: String?, atStart: Boolean): String? {
        val chosen = list.filter { ext ->
            ext.enabled && (ext.meta.runAt == RUN_START) == atStart && runsOn(ext.meta, url)
        }
        if (chosen.isEmpty()) return null
        return chosen.joinToString("\n") { wrap(it) }
    }

    /**
     * The scripts that run at the very start of a page, as one script the
     * WebView adds before anything of the page's own runs. Which of them apply
     * is decided inside the page from its own address, since the address is
     * not known when this is set up.
     */
    fun documentStartScript(list: List<Extension>): String? {
        val start = list.filter { it.enabled && it.meta.runAt == RUN_START }
        if (start.isEmpty()) return null
        val out = StringBuilder()
        out.append("(function () {\n")
        out.append("  if (window.top !== window) { return; }\n")
        out.append("  var href = String(location.href);\n")
        out.append("  if (!/^https?:/i.test(href)) { return; }\n")
        out.append("  function any(list) { for (var i = 0; i < list.length; i++) { try { if (new RegExp(list[i], 'i').test(href)) { return true; } } catch (e) {} } return false; }\n")
        start.forEach { ext ->
            val meta = ext.meta
            val inc = JSONArray()
            if (meta.everySite) inc.put("^.*$")
            meta.matches.mapNotNull { matchPatternRegex(it) }.forEach { inc.put(it) }
            meta.includes.mapNotNull { includeRegex(it) }.forEach { inc.put(it) }
            val exc = JSONArray()
            meta.excludes.forEach { rule ->
                val re = if (rule.contains("://") && !rule.startsWith("/")) {
                    matchPatternRegex(rule) ?: includeRegex(rule)
                } else {
                    includeRegex(rule)
                }
                if (re != null) exc.put(re)
            }
            out.append("  if (any($inc) && !any($exc)) {\n")
            out.append(wrap(ext))
            out.append("\n  }\n")
        }
        out.append("})();\n")
        return out.toString()
    }

    // ---- Keeping them --------------------------------------------------------

    @Volatile
    private var cache: List<Extension>? = null

    /** Goes up every time the list changes, so open tabs know to pick it up. */
    @Volatile
    var revision: Int = 0
        private set

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    @Synchronized
    fun list(context: Context): List<Extension> {
        cache?.let { return it }
        val loaded = try {
            val f = file(context)
            if (!f.exists()) {
                emptyList()
            } else {
                val arr = JSONArray(f.readText())
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    Extension(
                        id = o.optString("id"),
                        code = o.optString("code"),
                        enabled = o.optBoolean("enabled", true),
                        source = o.optString("source"),
                        requireCode = o.optString("requireCode"),
                        added = o.optLong("added")
                    )
                }.filter { it.id.isNotEmpty() && it.code.isNotEmpty() }
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "reading the extensions", e)
            emptyList()
        }
        cache = loaded
        return loaded
    }

    @Synchronized
    private fun write(context: Context, list: List<Extension>): Boolean {
        val arr = JSONArray()
        list.forEach { ext ->
            arr.put(
                JSONObject()
                    .put("id", ext.id)
                    .put("code", ext.code)
                    .put("enabled", ext.enabled)
                    .put("source", ext.source)
                    .put("requireCode", ext.requireCode)
                    .put("added", ext.added)
            )
        }
        return try {
            val f = file(context)
            val tmp = File(f.parentFile, "$FILE.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(f)) {
                f.writeText(arr.toString())
                tmp.delete()
            }
            cache = list
            revision++
            true
        } catch (e: Throwable) {
            CrashLog.record(context, "saving the extensions", e)
            false
        }
    }

    /**
     * Adds a script, or replaces the one with the same name and namespace, so
     * installing a newer copy updates it instead of making two.
     */
    fun install(context: Context, code: String, source: String, requireCode: String): Extension? {
        if (code.isBlank() || code.length > MAX_BYTES) return null
        val meta = parse(code)
        val now = list(context)
        val same = now.firstOrNull { it.meta.name == meta.name && it.meta.namespace == meta.namespace }
        val ext = Extension(
            id = same?.id ?: newId(),
            code = code,
            enabled = same?.enabled ?: true,
            source = source.ifEmpty { same?.source ?: "" },
            requireCode = requireCode,
            added = same?.added ?: System.currentTimeMillis()
        )
        val next = if (same == null) now + ext else now.map { if (it.id == same.id) ext else it }
        return if (write(context, next)) ext else null
    }

    fun find(context: Context, id: String): Extension? = list(context).firstOrNull { it.id == id }

    fun existing(context: Context, code: String): Extension? {
        val meta = parse(code)
        return list(context).firstOrNull { it.meta.name == meta.name && it.meta.namespace == meta.namespace }
    }

    fun setEnabled(context: Context, id: String, on: Boolean): Boolean =
        write(context, list(context).map { if (it.id == id) it.copy(enabled = on) else it })

    fun delete(context: Context, id: String): Boolean =
        write(context, list(context).filter { it.id != id })

    /** Replaces the code of one script he edited by hand; its header is read again. */
    fun update(context: Context, id: String, code: String): Boolean {
        if (code.isBlank() || code.length > MAX_BYTES) return false
        return write(context, list(context).map { if (it.id == id) it.copy(code = code) else it })
    }

    /** For tests: forget what was read so the file is read again. */
    fun forget() {
        cache = null
    }

    private fun newId(): String =
        java.util.UUID.randomUUID().toString().replace("-", "").take(12)

    // ---- Fetching -----------------------------------------------------------

    /** True when the address looks like a user script he may want to install. */
    fun looksLikeScript(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        return (path.startsWith("https://") || path.startsWith("http://")) && path.endsWith(".user.js")
    }

    /**
     * Fetches text from the network, on the caller's thread, refusing anything
     * that is not http(s) or that is larger than [MAX_BYTES].
     */
    fun fetch(url: String, userAgent: String?): String {
        val lower = url.lowercase()
        require(lower.startsWith("https://") || lower.startsWith("http://")) { "Only web addresses can be fetched" }
        var address = url
        var hops = 0
        while (true) {
            val conn = URL(address).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            if (!userAgent.isNullOrBlank()) conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "text/javascript, application/javascript, text/plain, */*")
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val next = conn.getHeaderField("Location") ?: throw IllegalStateException("Redirect with no address")
                    address = URL(URL(address), next).toString()
                    if (!address.lowercase().startsWith("http")) throw IllegalStateException("Redirect away from the web")
                    if (++hops > 5) throw IllegalStateException("Too many redirects")
                    continue
                }
                if (code !in 200..299) throw IllegalStateException("The server answered $code")
                conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw IllegalStateException("The file is too large")
                    }
                    return out.toString("UTF-8")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    /** Fetches every @require a script names, in order, as one piece of code. */
    fun fetchRequires(meta: Meta, base: String?, userAgent: String?): String {
        if (meta.requires.isEmpty()) return ""
        val out = StringBuilder()
        meta.requires.forEach { req ->
            val absolute = try {
                if (base.isNullOrBlank()) req else URL(URL(base), req).toString()
            } catch (e: Throwable) {
                req
            }
            out.append(fetch(absolute, userAgent)).append("\n;\n")
            if (out.length > MAX_BYTES) throw IllegalStateException("What it needs is too large")
        }
        return out.toString()
    }

    // ---- Ready-made ones ----------------------------------------------------

    /** A few small, useful extensions he can add with one tap. */
    val STARTERS: List<Pair<String, String>> = listOf(
        "Allow copy and text selection" to """
// ==UserScript==
// @name         Allow copy and text selection
// @namespace    bab.starters
// @description  Lets you select and copy text on sites that block it
// @version      1.0
// @match        *://*/*
// @run-at       document-end
// @grant        none
// ==/UserScript==
(function () {
  var style = document.createElement('style');
  style.textContent = '*{-webkit-user-select:text!important;user-select:text!important}';
  (document.head || document.documentElement).appendChild(style);
  ['copy', 'cut', 'selectstart', 'contextmenu'].forEach(function (name) {
    document.addEventListener(name, function (e) { e.stopPropagation(); }, true);
  });
})();
""".trimStart(),
        "Video speed buttons" to """
// ==UserScript==
// @name         Video speed buttons
// @namespace    bab.starters
// @description  A small bar on every video to play it slower or faster
// @version      1.0
// @match        *://*/*
// @run-at       document-idle
// @grant        none
// ==/UserScript==
(function () {
  var speeds = [1, 1.25, 1.5, 2];
  function attach(video) {
    if (video.__babSpeed) { return; }
    video.__babSpeed = true;
    var bar = document.createElement('div');
    bar.style.cssText = 'position:absolute;z-index:2147483647;top:6px;left:6px;display:flex;gap:4px;' +
      'font:12px sans-serif;opacity:.85';
    speeds.forEach(function (s) {
      var b = document.createElement('button');
      b.textContent = s + 'x';
      b.style.cssText = 'background:#000a;color:#fff;border:0;border-radius:6px;padding:3px 7px';
      b.addEventListener('click', function (e) { e.stopPropagation(); e.preventDefault(); video.playbackRate = s; });
      bar.appendChild(b);
    });
    var box = video.parentElement;
    if (!box) { return; }
    if (getComputedStyle(box).position === 'static') { box.style.position = 'relative'; }
    box.appendChild(bar);
  }
  function scan() { document.querySelectorAll('video').forEach(attach); }
  scan();
  new MutationObserver(scan).observe(document.documentElement, { childList: true, subtree: true });
})();
""".trimStart(),
        "Dark scrollbars" to """
// ==UserScript==
// @name         Dark scrollbars
// @namespace    bab.starters
// @description  Thin dark scrollbars on every page
// @version      1.0
// @match        *://*/*
// @run-at       document-start
// @grant        GM_addStyle
// ==/UserScript==
GM_addStyle('::-webkit-scrollbar{width:6px;height:6px}::-webkit-scrollbar-thumb{background:#555;border-radius:3px}::-webkit-scrollbar-track{background:transparent}');
""".trimStart()
    )
}
