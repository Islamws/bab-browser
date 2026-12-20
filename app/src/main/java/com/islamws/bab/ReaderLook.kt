package com.islamws.bab

/**
 * How the reader looks: following Bab's own light or dark, or one of three
 * looks of its own. Paper is a warm page with a faint grain, a darker edge and
 * a book's serif type, for reading something long.
 */
object ReaderLook {

    const val FOLLOW = 0
    const val DARK = 1
    const val LIGHT = 2
    const val PAPER = 3

    val names = listOf("Same as Bab", "Dark", "Light", "Paper")

    fun name(look: Int): String = names.getOrElse(clamp(look)) { names[0] }

    fun clamp(look: Int): Int = if (look in names.indices) look else FOLLOW

    const val SERIF = "'Noto Serif', Georgia, 'Times New Roman', serif"
    private const val SANS = "-apple-system, 'Roboto', sans-serif"

    class Colours(
        val scheme: String,
        val background: String,
        val text: String,
        val muted: String,
        val link: String,
        val code: String,
        val bodyFont: String,
        val extra: String = ""
    )

    val DARK_COLOURS = Colours("dark", "#121212", "#e6e1e5", "#b3afba", "#d0bcff", "#1e1e1e", SANS)
    val LIGHT_COLOURS = Colours("light", "#ffffff", "#1c1b1f", "#5f5b66", "#6750a4", "#f1eff4", SANS)

    /** A faint grain drawn by the page itself, so nothing is fetched. */
    private const val GRAIN = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='160' height='160'>" +
        "<filter id='n'><feTurbulence type='fractalNoise' baseFrequency='0.9' numOctaves='2' stitchTiles='stitch'/>" +
        "<feColorMatrix values='0 0 0 0 0.35  0 0 0 0 0.27  0 0 0 0 0.16  0 0 0 0.09 0'/></filter>" +
        "<rect width='100%' height='100%' filter='url(%23n)'/></svg>\")"

    val PAPER_COLOURS = Colours(
        "light", "#f3ead7", "#3a2f22", "#6f6150", "#8a4b2a", "#e8dcc3", SERIF,
        "background-image: $GRAIN; box-shadow: inset 0 0 120px rgba(90,60,20,0.18); min-height: 100vh;"
    )

    /** The colours for his choice; "Same as Bab" goes by Bab's own dark setting. */
    fun colours(look: Int, babIsDark: Boolean): Colours = when (clamp(look)) {
        DARK -> DARK_COLOURS
        LIGHT -> LIGHT_COLOURS
        PAPER -> PAPER_COLOURS
        else -> if (babIsDark) DARK_COLOURS else LIGHT_COLOURS
    }
}
