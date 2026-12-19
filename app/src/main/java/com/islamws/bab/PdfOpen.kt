package com.islamws.bab

/**
 * What Bab's PDF reader will open, decided before anything is fetched or drawn.
 *
 * The reader is the one screen another app can start, so it is also the one
 * place a stranger's request reaches Bab. A request with nothing to open, an
 * address that is not a web address, or a local path outside the folders Bab
 * keeps his files in is refused rather than drawn.
 */
object PdfOpen {

    /**
     * True when the request is one Bab may open: an address it may fetch, which
     * only Bab itself may name, or a file it may read.
     */
    fun acceptable(hasData: Boolean, scheme: String?, url: String?, fromBab: Boolean): Boolean {
        if (!url.isNullOrBlank()) return fromBab && isWeb(url)
        if (!hasData) return false
        return when ((scheme ?: "").lowercase()) {
            // Another app hands over a file it owns through its own provider.
            "content" -> true
            // A plain path is only ever Bab's own, because Bab's own screens are
            // the only thing that may name one.
            "file" -> fromBab
            else -> false
        }
    }

    /** A web address, which is the only kind of address the reader fetches. */
    fun isWeb(url: String): Boolean {
        val clean = url.trim().lowercase()
        return clean.startsWith("http://") || clean.startsWith("https://")
    }

    /**
     * True when a local path sits inside one of the folders Bab opens files
     * from. ".." is taken apart first, so a path cannot climb out of a folder it
     * was let into.
     */
    fun insideBab(path: String?, roots: List<String>): Boolean {
        if (path.isNullOrBlank()) return false
        val clean = normalize(path)
        return roots.any { root ->
            if (root.isBlank()) return@any false
            val inside = normalize(root).trimEnd('/')
            inside.isNotEmpty() && (clean == inside || clean.startsWith(inside + "/"))
        }
    }

    private fun normalize(path: String): String {
        val parts = ArrayList<String>()
        path.replace('\\', '/').split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(part)
            }
        }
        return "/" + parts.joinToString("/")
    }
}
