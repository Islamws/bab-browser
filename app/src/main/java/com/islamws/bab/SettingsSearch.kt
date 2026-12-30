package com.islamws.bab

/**
 * Whether a setting answers what he typed: every word he typed is somewhere
 * in it, in any order, capitals and Arabic letter forms not counting.
 */
object SettingsSearch {

    fun fold(text: String): String = text.lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي')
        .replace("-", "").replace("‑", "")

    fun matches(text: String, query: String): Boolean {
        val words = fold(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val hay = fold(text)
        return words.all { hay.contains(it) }
    }
}
