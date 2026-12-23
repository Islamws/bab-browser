package com.islamws.bab

/**
 * A small Markdown reader: headings, paragraphs, bold, italics, code, code
 * blocks, quotes, lists, links, pictures, rules and simple tables. Everything
 * he did not write as Markdown is escaped first, so a file cannot slip a
 * script or a frame into the page.
 */
object Markdown {

    fun isMarkdown(name: String?, mime: String?): Boolean {
        val type = (mime ?: "").lowercase().substringBefore(';').trim()
        if (type == "text/markdown" || type == "text/x-markdown") return true
        val n = (name ?: "").lowercase().trim()
        return n.endsWith(".md") || n.endsWith(".markdown")
    }

    fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Only web and mail links, and pictures from the web or inline. */
    private fun safeLink(url: String): String? {
        val u = url.trim()
        val lower = u.lowercase()
        return if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || lower.startsWith("#")) u else null
    }

    private fun safePicture(url: String): String? {
        val lower = url.trim().lowercase()
        return if (lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("data:image/")) url.trim() else null
    }

    /** One line's own marks, on text already escaped. */
    fun inline(escaped: String): String {
        val codes = ArrayList<String>()
        var s = Regex("`([^`]+)`").replace(escaped) { m ->
            codes.add("<code>" + m.groupValues[1] + "</code>")
            "\u0000" + (codes.size - 1) + "\u0000"
        }
        s = Regex("!\\[([^\\]]*)\\]\\(([^)\\s]+)(?:\\s+&quot;[^&]*&quot;)?\\)").replace(s) { m ->
            val src = safePicture(m.groupValues[2].replace("&amp;", "&"))
            if (src == null) m.groupValues[1] else "<img alt=\"" + m.groupValues[1] + "\" src=\"" + escape(src) + "\">"
        }
        s = Regex("\\[([^\\]]+)\\]\\(([^)\\s]+)(?:\\s+&quot;[^&]*&quot;)?\\)").replace(s) { m ->
            val href = safeLink(m.groupValues[2].replace("&amp;", "&"))
            if (href == null) m.groupValues[1] else "<a href=\"" + escape(href) + "\">" + m.groupValues[1] + "</a>"
        }
        s = Regex("&lt;(https?://[^\\s&]+)&gt;").replace(s) { m -> "<a href=\"" + m.groupValues[1] + "\">" + m.groupValues[1] + "</a>" }
        s = Regex("\\*\\*(.+?)\\*\\*").replace(s, "<strong>$1</strong>")
        s = Regex("__(.+?)__").replace(s, "<strong>$1</strong>")
        s = Regex("(?<![\\w*])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![\\w*])").replace(s, "<em>$1</em>")
        s = Regex("(?<![\\w_])_(?!\\s)(.+?)(?<!\\s)_(?![\\w_])").replace(s, "<em>$1</em>")
        s = Regex("~~(.+?)~~").replace(s, "<del>$1</del>")
        s = Regex("\u0000(\\d+)\u0000").replace(s) { m -> codes[m.groupValues[1].toInt()] }
        return s
    }

    fun toHtml(markdown: String): String {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = StringBuilder()
        var i = 0
        val paragraph = ArrayList<String>()
        fun flush() {
            if (paragraph.isNotEmpty()) {
                out.append("<p dir=\"auto\">").append(paragraph.joinToString("<br>") { inline(escape(it.trim())) }).append("</p>\n")
                paragraph.clear()
            }
        }
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    flush()
                    val fence = trimmed.take(3)
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                        code.append(escape(lines[i])).append('\n')
                        i++
                    }
                    out.append("<pre><code>").append(code).append("</code></pre>\n")
                }
                trimmed.isEmpty() -> flush()
                Regex("^#{1,6}\\s").containsMatchIn(trimmed) -> {
                    flush()
                    val level = trimmed.takeWhile { it == '#' }.length
                    val text = trimmed.drop(level).trim().trimEnd('#').trim()
                    out.append("<h$level dir=\"auto\">").append(inline(escape(text))).append("</h$level>\n")
                }
                Regex("^(\\*\\s*\\*\\s*\\*|-\\s*-\\s*-|_\\s*_\\s*_)[\\s*_-]*$").matches(trimmed) -> {
                    flush()
                    out.append("<hr>\n")
                }
                trimmed.startsWith(">") -> {
                    flush()
                    val quote = ArrayList<String>()
                    while (i < lines.size && lines[i].trim().startsWith(">")) {
                        quote.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                        i++
                    }
                    out.append("<blockquote>").append(toHtml(quote.joinToString("\n"))).append("</blockquote>\n")
                    continue
                }
                Regex("^([-*+]|\\d+[.)])\\s+").containsMatchIn(trimmed) -> {
                    flush()
                    val ordered = trimmed.first().isDigit()
                    out.append(if (ordered) "<ol dir=\"auto\">" else "<ul dir=\"auto\">")
                    while (i < lines.size && Regex("^\\s*([-*+]|\\d+[.)])\\s+").containsMatchIn(lines[i])) {
                        var item = lines[i].trim().replaceFirst(Regex("^([-*+]|\\d+[.)])\\s+"), "")
                        val box = Regex("^\\[([ xX])]\\s+").find(item)
                        if (box != null) {
                            item = (if (box.groupValues[1] == " ") "☐ " else "☑ ") + item.substring(box.value.length)
                        }
                        out.append("<li>").append(inline(escape(item))).append("</li>")
                        i++
                    }
                    out.append(if (ordered) "</ol>\n" else "</ul>\n")
                    continue
                }
                trimmed.startsWith("|") && i + 1 < lines.size && Regex("^\\|?\\s*:?-{3,}").containsMatchIn(lines[i + 1].trim()) -> {
                    flush()
                    fun cells(row: String) = row.trim().trim('|').split('|').map { inline(escape(it.trim())) }
                    out.append("<table dir=\"auto\"><tr>")
                    cells(trimmed).forEach { out.append("<th>").append(it).append("</th>") }
                    out.append("</tr>")
                    i += 2
                    while (i < lines.size && lines[i].trim().startsWith("|")) {
                        out.append("<tr>")
                        cells(lines[i]).forEach { out.append("<td>").append(it).append("</td>") }
                        out.append("</tr>")
                        i++
                    }
                    out.append("</table>\n")
                    continue
                }
                else -> paragraph.add(line)
            }
            i++
        }
        flush()
        return out.toString()
    }

    /** The whole page: no scripts, no frames, only the pictures the file names. */
    fun page(markdown: String, title: String, dark: Boolean): String {
        val bg = if (dark) "#121216" else "#ffffff"
        val fg = if (dark) "#e7e5ee" else "#1d1b22"
        val soft = if (dark) "#22202b" else "#f3f1f7"
        val line = if (dark) "#34303f" else "#dedbe6"
        val accent = if (dark) "#b8a9ff" else "#5b4bd6"
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src https: http: data:; style-src 'unsafe-inline'\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<title>" + escape(title) + "</title><style>" +
            "body{background:$bg;color:$fg;font-family:sans-serif;line-height:1.65;padding:18px 18px 60px;margin:0;word-wrap:break-word}" +
            "h1,h2{border-bottom:1px solid $line;padding-bottom:.3em}a{color:$accent}" +
            "code{background:$soft;padding:.15em .35em;border-radius:6px;font-size:.92em}" +
            "pre{background:$soft;padding:12px;border-radius:12px;overflow:auto}pre code{background:none;padding:0}" +
            "blockquote{margin:0;padding:0 1em;border-inline-start:4px solid $accent;opacity:.85}" +
            "img{max-width:100%}table{border-collapse:collapse;display:block;overflow:auto}" +
            "th,td{border:1px solid $line;padding:6px 10px}hr{border:0;border-top:1px solid $line}" +
            "</style></head><body>" + toHtml(markdown) + "</body></html>"
    }
}
