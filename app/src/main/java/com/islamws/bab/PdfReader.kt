package com.islamws.bab

/**
 * The rules for Bab's own PDF reader, kept apart from the screen so they can
 * be checked: what counts as a PDF, how wide a page is drawn, and how a page's
 * height follows from its width.
 */
object PdfReader {

    /** Drawn sharper than this the pages cost too much memory to keep a few at hand. */
    const val MAX_RENDER_FACTOR = 1.6f

    fun isPdf(name: String?, mime: String?): Boolean {
        val type = (mime ?: "").lowercase().substringBefore(';').trim()
        if (type == "application/pdf" || type == "application/x-pdf") return true
        val n = (name ?: "").lowercase().trim()
        return n.endsWith(".pdf")
    }

    /** The width a page's picture is drawn at for the list's width and the zoom. */
    fun renderWidth(baseWidth: Int, zoom: Float): Int =
        (baseWidth * zoom.coerceIn(1f, MAX_RENDER_FACTOR)).toInt().coerceAtLeast(1)

    /** A page shown [width] wide keeps its own shape. */
    fun heightFor(width: Int, pageWidth: Int, pageHeight: Int): Int {
        if (pageWidth <= 0 || pageHeight <= 0) return (width * 1.414f).toInt()
        return (width.toLong() * pageHeight / pageWidth).toInt()
    }

    /** "3 / 20" for the counter. */
    fun counter(firstVisible: Int, count: Int): String =
        if (count <= 0) "" else (firstVisible.coerceIn(0, count - 1) + 1).toString() + " / " + count
}
