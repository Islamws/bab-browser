package com.islamws.bab

/**
 * A small JSON reader: objects, arrays, strings, numbers, true, false and null,
 * which is everything a page's own data uses.
 *
 * It is here rather than the device's JSON classes because the reading of a
 * page has to be checkable without a phone, and the device's classes are not
 * there to be checked in a plain test.
 */
object MiniJson {

    fun parse(text: String): Any? {
        val reader = Reader(text)
        return reader.value()
    }

    /** The object at a path of keys, or null when anything along it is missing. */
    fun at(value: Any?, vararg keys: String): Map<String, Any?>? {
        var here = value
        for (key in keys) {
            here = (here as? Map<*, *>)?.get(key) ?: return null
        }
        return here as? Map<String, Any?>
    }

    fun text(value: Any?): String? = when (value) {
        is String -> value
        else -> null
    }

    fun number(value: Any?): Double? = when (value) {
        is Double -> value
        is String -> value.toDoubleOrNull()
        else -> null
    }

    fun list(value: Any?): List<Any?> = when (value) {
        is List<*> -> value
        else -> emptyList()
    }

    private class Reader(private val text: String) {
        private var at = 0

        fun value(): Any? {
            skipSpace()
            if (at >= text.length) return null
            return when (text[at]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> stringValue()
                't' -> { at += 4; true }
                'f' -> { at += 5; false }
                'n' -> { at += 4; null }
                else -> numberValue()
            }
        }

        private fun skipSpace() {
            while (at < text.length && text[at].isWhitespace()) at++
        }

        private fun objectValue(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            at++
            skipSpace()
            if (at < text.length && text[at] == '}') {
                at++
                return out
            }
            while (at < text.length) {
                skipSpace()
                if (at >= text.length || text[at] != '"') break
                val key = stringValue()
                skipSpace()
                if (at < text.length && text[at] == ':') at++
                out[key] = value()
                skipSpace()
                if (at < text.length && text[at] == ',') {
                    at++
                    continue
                }
                if (at < text.length && text[at] == '}') at++
                break
            }
            return out
        }

        private fun arrayValue(): List<Any?> {
            val out = ArrayList<Any?>()
            at++
            skipSpace()
            if (at < text.length && text[at] == ']') {
                at++
                return out
            }
            while (at < text.length) {
                out.add(value())
                skipSpace()
                if (at < text.length && text[at] == ',') {
                    at++
                    continue
                }
                if (at < text.length && text[at] == ']') at++
                break
            }
            return out
        }

        private fun stringValue(): String {
            val out = StringBuilder()
            at++
            while (at < text.length) {
                val c = text[at]
                when {
                    c == '"' -> {
                        at++
                        return out.toString()
                    }
                    c == '\\' -> {
                        at++
                        if (at >= text.length) break
                        when (val escape = text[at]) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            'r' -> out.append('\r')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'u' -> {
                                val end = minOf(at + 5, text.length)
                                val digits = text.substring(at + 1, end)
                                digits.toIntOrNull(16)?.let { out.append(it.toChar()) }
                                at = end - 1
                            }
                            else -> out.append(escape)
                        }
                        at++
                    }
                    else -> {
                        out.append(c)
                        at++
                    }
                }
            }
            return out.toString()
        }

        private fun numberValue(): Double? {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] in "+-.eE")) at++
            return text.substring(start, at).toDoubleOrNull()
        }
    }
}
