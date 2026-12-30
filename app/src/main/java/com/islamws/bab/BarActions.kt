package com.islamws.bab

/**
 * What a button on the bar, a swipe on the bar or a shortcut on the tabs
 * screen can do. One list, so the three always offer the same things under
 * the same names. Every key but [FORWARD] and [TOOLS] is a quick-panel key
 * and runs through the panel's own code.
 */
object BarActions {

    const val FORWARD = "forward"
    const val TOOLS = "tools"

    /** Buttons the bar takes beside the address, at most. */
    const val MAX_BUTTONS = 3

    /** Shortcuts on the tabs screen, at most. */
    const val MAX_SHORTCUTS = 3

    class Choice(val key: String, val label: String, val icon: Int)

    val CHOICES = listOf(
        Choice(FORWARD, "Forward", R.drawable.ic_forward),
        Choice(QuickPanel.RELOAD, "Reload", R.drawable.ic_refresh),
        Choice(QuickPanel.BOOKMARK, "Bookmark", R.drawable.ic_star),
        Choice(QuickPanel.SAVE_LATER, "Read later", R.drawable.ic_later),
        Choice(QuickPanel.READER, "Reader", R.drawable.ic_reader),
        Choice(QuickPanel.DOWNLOADS, "Downloads", R.drawable.ic_download),
        Choice(QuickPanel.BOOKMARKS, "Bookmarks", R.drawable.ic_bookmarks),
        Choice(QuickPanel.HISTORY, "History", R.drawable.ic_history),
        Choice(QuickPanel.SHARE, "Share", R.drawable.ic_share),
        Choice(QuickPanel.COPY, "Copy link", R.drawable.ic_link),
        Choice(QuickPanel.FIND, "Find", R.drawable.ic_find),
        Choice(QuickPanel.TRANSLATE, "Translate", R.drawable.ic_translate),
        Choice(QuickPanel.SCREENSHOT, "Screenshot", R.drawable.ic_screenshot),
        Choice(QuickPanel.DESKTOP, "Desktop", R.drawable.ic_desktop),
        Choice(QuickPanel.PRIVATE, "Incognito", R.drawable.ic_incognito),
        Choice(TOOLS, "All tools", R.drawable.ic_grid)
    )

    fun find(key: String?): Choice? = CHOICES.firstOrNull { it.key == key }

    fun label(key: String?): String = find(key)?.label ?: "Off"

    /** Ready-made sets of bar buttons. The first is the bar as it always was. */
    val PRESETS = listOf(
        "As it was" to emptyList(),
        "Classic" to listOf(FORWARD, QuickPanel.RELOAD),
        "Reading" to listOf(QuickPanel.SAVE_LATER, QuickPanel.READER),
        "Power user" to listOf(QuickPanel.RELOAD, QuickPanel.BOOKMARK, QuickPanel.DOWNLOADS)
    )

    fun encode(keys: List<String>): String = keys.joinToString(",")

    /** Known keys only, each once, at most [most]. */
    fun decode(text: String?, most: Int): List<String> =
        (text ?: "").split(',').map { it.trim() }.filter { find(it) != null }.distinct().take(most)

    /** Adds the key, or takes it away; a full list takes nothing more. */
    fun toggle(keys: List<String>, key: String, most: Int): List<String> = when {
        key in keys -> keys - key
        keys.size >= most -> keys
        find(key) == null -> keys
        else -> keys + key
    }

    /** How far the title may grow when the bar carries [buttons] more, in dp. */
    fun titleRoom(buttons: Int): Int = (200 - 36 * buttons).coerceAtLeast(92)
}
