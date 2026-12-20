package com.islamws.bab

import org.json.JSONArray
import org.json.JSONObject

/**
 * The part of the ad lists that hides what is left on the page once the ad
 * itself is stopped: the empty boxes, the "sponsored" blocks, the banners a
 * site serves from its own address.
 *
 * Only plain CSS selectors are used (`##.ad-box`, `site.com##.promo`, and their
 * `#@#` exceptions). Anything that needs a script or a selector the browser
 * does not have is skipped rather than guessed at, and every selector is its
 * own rule, so one the browser cannot read never takes others down with it.
 */
class Cosmetic {

    /** Hidden on every site. */
    val generic = LinkedHashSet<String>()

    /** Generic selectors the lists say never to hide anywhere. */
    private val genericExceptions = HashSet<String>()

    /** Hidden on one site and its subdomains. */
    private val specific = HashMap<String, MutableList<String>>()

    /** Selectors not to hide on one site, generic or not. */
    private val exceptions = HashMap<String, MutableSet<String>>()

    /** Sites where nothing generic is hidden ($generichide). */
    private val noGeneric = HashSet<String>()

    /** Sites where nothing is hidden at all ($elemhide). */
    private val noCosmetic = HashSet<String>()

    /** The lines this was built from, so it can be written back out. */
    val raw = ArrayList<String>()

    val size: Int get() = generic.size + specific.values.sumOf { it.size }

    fun addLine(line: String): Boolean {
        val text = line.trim()
        if (text.isEmpty() || text.startsWith("!") || text.startsWith("[")) return false
        val kept = when {
            text.startsWith("@@") && text.contains('$') -> switchLine(text)
            text.contains("#@#") -> hidingLine(text, "#@#", true)
            text.contains("##") -> hidingLine(text, "##", false)
            else -> false
        }
        if (kept) raw.add(text)
        return kept
    }

    /** `@@||site^$generichide` or `$elemhide`: hiding switched off for a site. */
    private fun switchLine(text: String): Boolean {
        val dollar = text.lastIndexOf('$')
        val options = text.substring(dollar + 1).split(',').map { it.trim() }
        val generic = options.any { it == "generichide" || it == "ghide" }
        val all = options.any { it == "elemhide" || it == "ehide" }
        if (!generic && !all) return false
        val pattern = text.substring(2, dollar)
        if (!pattern.startsWith("||")) return false
        val host = pattern.substring(2).removeSuffix("^").removeSuffix("/").lowercase()
        if (host.isEmpty() || host.any { it == '*' || it == '/' || it == '^' || it == '|' }) return false
        if (all) noCosmetic.add(host) else noGeneric.add(host)
        return true
    }

    private fun hidingLine(text: String, marker: String, exception: Boolean): Boolean {
        val at = text.indexOf(marker)
        val domainsPart = text.substring(0, at)
        val selector = text.substring(at + marker.length).trim()
        if (!usable(selector)) return false
        val positive = ArrayList<String>()
        val negative = ArrayList<String>()
        if (domainsPart.isNotEmpty()) {
            domainsPart.split(',').forEach { raw ->
                val d = raw.trim().lowercase()
                when {
                    d.isEmpty() -> Unit
                    d.contains('*') || d.contains('/') -> Unit
                    d.startsWith("~") -> negative.add(d.substring(1).removePrefix("www."))
                    else -> positive.add(d.removePrefix("www."))
                }
            }
            // Only wildcard domains like site.*, which are not read here.
            if (positive.isEmpty() && negative.isEmpty()) return false
        }
        if (exception) {
            if (positive.isEmpty()) {
                genericExceptions.add(selector)
            } else {
                positive.forEach { exceptions.getOrPut(it) { HashSet() }.add(selector) }
            }
            return true
        }
        if (positive.isEmpty()) {
            generic.add(selector)
        } else {
            positive.forEach { specific.getOrPut(it) { ArrayList() }.add(selector) }
        }
        negative.forEach { exceptions.getOrPut(it) { HashSet() }.add(selector) }
        return true
    }

    /** The site and every domain above it: a.b.site.com, b.site.com, site.com, com. */
    private fun ladder(host: String): List<String> {
        val out = ArrayList<String>()
        var probe = host.lowercase().removePrefix("www.")
        while (probe.isNotEmpty()) {
            out.add(probe)
            val dot = probe.indexOf('.')
            if (dot < 0) break
            probe = probe.substring(dot + 1)
        }
        return out
    }

    fun hidesAnythingOn(host: String): Boolean = ladder(host).none { it in noCosmetic }

    fun genericOn(host: String): Boolean = hidesAnythingOn(host) && ladder(host).none { it in noGeneric }

    /** The selectors to hide on this site: its own, and the generic ones if [withGeneric]. */
    fun selectorsFor(host: String, withGeneric: Boolean): List<String> {
        if (host.isEmpty() || !hidesAnythingOn(host)) return emptyList()
        val steps = ladder(host)
        val skip = HashSet<String>()
        steps.forEach { d -> exceptions[d]?.let { skip.addAll(it) } }
        val out = LinkedHashSet<String>()
        steps.forEach { d -> specific[d]?.forEach { if (it !in skip && it !in genericExceptions) out.add(it) } }
        if (withGeneric && genericOn(host)) {
            generic.forEach { if (it !in skip && it !in genericExceptions) out.add(it) }
        }
        return out.toList()
    }

    /** A script that adds this site's own hiding rules to the page, once. */
    fun pageScript(host: String, withGeneric: Boolean): String? {
        val selectors = selectorsFor(host, withGeneric)
        if (selectors.isEmpty()) return null
        val css = selectors.joinToString("\n") { "$it{display:none!important}" }
        return """
            (function () {
              if (document.getElementById('__babHideSite')) { return; }
              var root = document.head || document.documentElement;
              if (!root) { return; }
              var style = document.createElement('style');
              style.id = '__babHideSite';
              style.textContent = ${JSONObject.quote(css)};
              root.appendChild(style);
            })();
        """.trimIndent()
    }

    /**
     * The generic rules as one script the WebView runs at the very start of
     * every page, before anything of the page's own. The page's address is
     * not known when it is set up, so the sites to leave alone and the
     * exceptions per site go in with it and are read inside the page.
     * [offHosts] are the sites he switched the shield off for.
     */
    fun documentStartScript(offHosts: Set<String>): String? {
        val selectors = generic.filter { it !in genericExceptions }
        if (selectors.isEmpty()) return null
        val off = JSONArray()
        (noGeneric + noCosmetic + offHosts.map { it.lowercase().removePrefix("www.") }).forEach { off.put(it) }
        val except = JSONObject()
        val genericSet = generic
        exceptions.forEach { (domain, set) ->
            val relevant = set.filter { it in genericSet }
            if (relevant.isNotEmpty()) except.put(domain, JSONArray(relevant))
        }
        val list = JSONArray(selectors)
        return """
(function () {
  if (window.top !== window) { return; }
  var h = String(location.hostname || '').toLowerCase().replace(/^www\./, '');
  if (!h || !/^https?:/.test(location.protocol)) { return; }
  var off = $off;
  for (var i = 0; i < off.length; i++) {
    if (h === off[i] || h.slice(-off[i].length - 1) === '.' + off[i]) { return; }
  }
  var except = $except, skip = {};
  var parts = h.split('.');
  for (var p = 0; p < parts.length; p++) {
    var e = except[parts.slice(p).join('.')];
    if (e) { for (var k = 0; k < e.length; k++) { skip[e[k]] = 1; } }
  }
  var all = $list, out = [];
  for (var j = 0; j < all.length; j++) {
    if (!skip[all[j]]) { out.push(all[j] + '{display:none!important}'); }
  }
  function put() {
    if (document.getElementById('__babHide')) { return true; }
    var root = document.head || document.documentElement;
    if (!root) { return false; }
    var style = document.createElement('style');
    style.id = '__babHide';
    style.textContent = out.join('\n');
    root.appendChild(style);
    return true;
  }
  if (!put()) {
    var watch = new MutationObserver(function () { if (put()) { watch.disconnect(); } });
    watch.observe(document, { childList: true, subtree: true });
  }
})();
""".trimStart()
    }

    companion object {

        private val PROCEDURAL = listOf(
            ":-abp-", ":has-text(", ":contains(", ":xpath(", ":matches-css", ":upward(",
            ":remove(", ":style(", ":min-text-length(", ":watch-attr(", ":matches-path(",
            ":matches-attr(", ":matches-prop(", ":others(", ":if(", ":if-not(",
            ":nth-ancestor(", ":remove-attr(", ":remove-class(", ":matches-media("
        )

        /** True for a plain CSS selector the browser can use as it is. */
        fun usable(selector: String): Boolean {
            if (selector.isEmpty() || selector.length > 1000) return false
            if (selector.startsWith("+js") || selector.startsWith("^") || selector.startsWith("%")) return false
            if (selector.contains('{') || selector.contains('}')) return false
            if (selector.contains("</") || selector.contains("<style", ignoreCase = true)) return false
            if (PROCEDURAL.any { selector.contains(it) }) return false
            if (selector.count { it == '"' } % 2 != 0) return false
            if (selector.count { it == '(' } != selector.count { it == ')' }) return false
            if (selector.count { it == '[' } != selector.count { it == ']' }) return false
            return true
        }

        fun parse(lines: Sequence<String>): Cosmetic {
            val out = Cosmetic()
            lines.forEach { out.addLine(it) }
            return out
        }
    }
}
