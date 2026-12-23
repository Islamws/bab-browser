package com.islamws.bab

/**
 * Commands typed in the address bar, started with ">": ">settings" opens
 * Settings instead of searching for the word. The same names answer in
 * Arabic, because the bar is where he already types Arabic.
 *
 * Only places Bab already has. A command that needs the page in front of
 * him (reader, desktop) says so itself when there is no page.
 */
object Commands {

    enum class Command(val word: String, val label: String, val aliases: List<String>) {
        SETTINGS("settings", "Settings", listOf("الإعدادات", "اعدادات")),
        DOWNLOADS("downloads", "Downloads", listOf("التنزيلات", "تنزيلات")),
        HISTORY("history", "History", listOf("السجل", "سجل")),
        BOOKMARKS("bookmarks", "Bookmarks", listOf("المفضلة", "العلامات")),
        PRIVATE("private", "Private tab", listOf("خاص", "تصفح خاص")),
        READER("reader", "Reader", listOf("القارئ", "قارئ")),
        DESKTOP("desktop", "Desktop site", listOf("كمبيوتر", "سطح المكتب")),
        NEW_TAB("newtab", "New tab", listOf("new tab", "تبويب جديد")),
        SPACES("spaces", "Spaces", listOf("المساحات", "مساحات")),
        FIND("find", "Find in page", listOf("بحث في الصفحة")),
        LATER("later", "Read later", listOf("اقرأ لاحقًا", "لاحقا")),
        RELOAD("reload", "Reload", listOf("تحديث", "إعادة تحميل"))
    }

    /** Whether what he typed is a command at all: it starts with ">". */
    fun isCommand(text: String): Boolean = text.trimStart().startsWith(">")

    /** The word after ">", cleaned the way matching wants it. */
    fun typed(text: String): String =
        text.trim().removePrefix(">").trim().lowercase()

    /** The command named exactly, or null when the word names nothing. */
    fun parse(text: String): Command? {
        if (!isCommand(text)) return null
        val word = typed(text)
        if (word.isEmpty()) return null
        return Command.values().firstOrNull { command ->
            command.word == word || command.aliases.any { it.lowercase() == word }
        }
    }

    /**
     * The commands worth offering for what he has typed after ">": the ones
     * whose name or Arabic alias starts with it. An empty word offers all,
     * so ">" alone is a menu.
     */
    fun matching(text: String): List<Command> {
        if (!isCommand(text)) return emptyList()
        val word = typed(text)
        if (word.isEmpty()) return Command.values().toList()
        return Command.values().filter { command ->
            command.word.startsWith(word) ||
                command.aliases.any { it.lowercase().startsWith(word) }
        }
    }
}
