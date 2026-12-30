package com.islamws.bab

/**
 * The parts of "Grab files from a site" that need no network: finding the
 * links in a page, deciding which are pages to walk on and which are files,
 * and staying on his site.
 */
object Crawler {

    const val IMAGES = "images"
    const val VIDEOS = "videos"
    const val AUDIO = "audio"
    const val DOCUMENTS = "documents"
    const val ARCHIVES = "archives"

    val KINDS = listOf(IMAGES, VIDEOS, AUDIO, DOCUMENTS, ARCHIVES)

    val LABELS = mapOf(
        IMAGES to "Pictures",
        VIDEOS to "Videos",
        AUDIO to "Music and sound",
        DOCUMENTS to "Documents",
        ARCHIVES to "Archives and apps"
    )

    private val ENDINGS = mapOf(
        IMAGES to setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "avif", "heic", "tif", "tiff"),
        VIDEOS to setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "wmv", "flv"),
        AUDIO to setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "wma"),
        DOCUMENTS to setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "epub", "csv", "odt", "ods", "rtf"),
        ARCHIVES to setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "apk", "iso", "exe", "msi", "dmg")
    )

    private val PAGE_ENDINGS = setOf("", "html", "htm", "php", "asp", "aspx", "jsp", "shtml", "cfm")

    /** Most pages one grab looks at, so a big site cannot run on for ever. */
    const val MAX_PAGES = 300

    /** Most files one grab offers. */
    const val MAX_FILES = 2000

    private val ATTRIBUTE = Regex("(?i)\\b(?:href|src|data-src|data-original|poster)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
    private val SRCSET = Regex("(?i)\\bsrcset\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")

    /** Every address a page points to, made whole against [base], without #parts, http(s) only. */
    fun links(html: String, base: String): List<String> {
        val raw = ArrayList<String>()
        ATTRIBUTE.findAll(html).forEach { m ->
            raw.add(m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] })
        }
        SRCSET.findAll(html).forEach { m ->
            m.groupValues[1].ifEmpty { m.groupValues[2] }.split(',').forEach { part ->
                part.trim().substringBefore(' ').takeIf { it.isNotEmpty() }?.let { raw.add(it) }
            }
        }
        val out = LinkedHashSet<String>()
        raw.forEach { link -> resolve(base, link)?.let { out.add(it) } }
        return out.toList()
    }

    fun resolve(base: String, link: String): String? {
        val text = link.trim().replace("&amp;", "&")
        if (text.isEmpty() || text.startsWith("#")) return null
        val lower = text.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("mailto:") || lower.startsWith("data:") ||
            lower.startsWith("tel:") || lower.startsWith("blob:")
        ) return null
        return try {
            val whole = java.net.URI(base).resolve(text.replace(" ", "%20")).toString().substringBefore('#')
            if (whole.startsWith("http://") || whole.startsWith("https://")) whole else null
        } catch (e: Exception) {
            null
        }
    }

    /** The ending of the address's last part, lower case, without the query. */
    fun ending(url: String): String {
        val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?').substringBefore('#')
        val last = path.substringAfterLast('/')
        if (!last.contains('.')) return ""
        return last.substringAfterLast('.').lowercase().take(6)
    }

    /** Which kind of file the address is, or null for a page (or something else). */
    fun kind(url: String): String? {
        val end = ending(url)
        return ENDINGS.entries.firstOrNull { end in it.value }?.key
    }

    /** Whether the address looks like another page to walk on to. */
    fun isPage(url: String): Boolean = ending(url) in PAGE_ENDINGS

    private fun host(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').lowercase().removePrefix("www.")

    /** The same site: the same host, or one under it. */
    fun sameSite(url: String, root: String): Boolean {
        val a = host(url)
        val b = host(root)
        return a.isNotEmpty() && (a == b || a.endsWith(".$b"))
    }

    /** Endings he typed ("pdf, .zip mp3") as a set; empty means "the kinds he ticked". */
    fun endings(typed: String): Set<String> =
        typed.split(',', ' ', ';').map { it.trim().removePrefix(".").lowercase() }.filter { it.isNotEmpty() }.toSet()

    /** Whether a file is one he wants: its ending if he typed some, else its kind. */
    fun wanted(url: String, kinds: Set<String>, typed: Set<String>): Boolean {
        if (typed.isNotEmpty()) return ending(url) in typed
        val k = kind(url) ?: return false
        return k in kinds
    }
}
