package com.islamws.bab

/**
 * The rules for Bab's own PDF reader, kept apart from the screen so they can
 * be checked: what counts as a PDF, how wide a page is drawn, and how a page's
 * height follows from its width.
 */
object PdfReader {

    /** Drawn sharper than this the pages cost too much memory to keep a few at hand. */
    const val MAX_RENDER_FACTOR = 1.6f

    /**
     * The tallest a page is drawn at. A printed page is nowhere near this; a
     * long page saved from a site can be ten times it, and one bitmap that tall
     * asks for more memory than the phone will give, which is how a page ends up
     * permanently blank.
     */
    const val MAX_PAGE_HEIGHT = 4096

    /** The most of the heap the page pictures may take, however big the heap is. */
    const val MAX_CACHE_BYTES = 48 * 1024 * 1024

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

    /**
     * The size a page is actually drawn at: the width asked for and the page's
     * own shape, unless that would be taller than [MAX_PAGE_HEIGHT]. A page that
     * long is drawn smaller, keeping its shape, so the whole of it still fits in
     * one picture; the sheet it is shown on keeps the page's real shape, so the
     * smaller picture is only softer, never stretched.
     */
    fun renderSize(width: Int, pageWidth: Int, pageHeight: Int): Pair<Int, Int> {
        val wide = width.coerceAtLeast(1)
        val tall = heightFor(wide, pageWidth, pageHeight).coerceAtLeast(1)
        if (tall <= MAX_PAGE_HEIGHT) return wide to tall
        val smaller = (MAX_PAGE_HEIGHT.toLong() * wide / tall).toInt().coerceAtLeast(1)
        return smaller to MAX_PAGE_HEIGHT
    }

    /**
     * How many bytes of page pictures the reader may keep: an eighth of the heap,
     * never more than [MAX_CACHE_BYTES]. On a 512 MB heap an eighth is 64 MB, so
     * the ceiling is what decides it and the pictures get 48; a fifth would be a
     * hundred, which leaves the rest of the app nothing.
     */
    fun cacheBytes(maxMemory: Long): Int =
        (maxMemory / 8).coerceIn(4L * 1024 * 1024, MAX_CACHE_BYTES.toLong()).toInt()

    /** "3 / 20" for the counter. */
    fun counter(firstVisible: Int, count: Int): String =
        if (count <= 0) "" else (firstVisible.coerceIn(0, count - 1) + 1).toString() + " / " + count

    /** The page a typed number means, counted from 0, or null when there is none. */
    fun pageFor(typed: String, count: Int): Int? {
        val n = typed.trim().toIntOrNull() ?: return null
        return if (n in 1..count) n - 1 else null
    }
}
