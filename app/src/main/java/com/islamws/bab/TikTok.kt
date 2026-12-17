package com.islamws.bab

import java.net.HttpURLConnection

/**
 * A TikTok post, read from the page's own data.
 *
 * TikTok carries the post in a script tag of its page, so this reads the page
 * the way a browser would and takes what the page itself says the post offers:
 * the copies it serves, the post's own sound, and the pictures of a photo post.
 *
 * Two rules live here. The copy Bab offers by default is the best one the page
 * serves without a watermark, and a post whose only copy carries one is marked
 * as such rather than quietly treated as clean: nothing here edits a watermark
 * out of anything.
 *
 * Everything about the page's shape is in this one file, so the day TikTok
 * changes it the fix is here and the tests beside it say what broke.
 */
object TikTok {

    /** One copy of the post Bab could fetch. */
    class Copy(val label: String, val url: String, val height: Int, val watermark: Boolean)

    class Post(
        /** The copies, best first: the highest quality without a watermark leads. */
        val copies: List<Copy>,
        /** The post's own sound, when the page names one. */
        val audio: String?,
        /** A photo post's pictures, in the post's own order. */
        val photos: List<String>,
        /** True when every copy the page serves carries a watermark. */
        val onlyWatermarked: Boolean
    )

    sealed class Read {
        class Found(val post: Post) : Read()
        class Refused(val reason: String) : Read()
    }

    /** The name a copy that carries the watermark is given, so he is never misled. */
    const val WATERMARK = "With watermark"

    const val NOT_A_POST = "TikTok did not send this post, so Bab could not read it"
    const val NOT_AVAILABLE =
        "This TikTok post is not available: it may be private, deleted, or not shown in this country"
    const val NO_ANSWER = "TikTok did not answer, so the post could not be read"
    const val CHECK = "TikTok asked for a check, so Bab could not read the post"

    /**
     * The name the post page is asked with. TikTok's mobile page is a shell that
     * carries no post at all - its data is fetched afterwards by its own scripts -
     * while the desktop page carries the post inside it. So this one page is read
     * as a desktop browser would read it; the rest of Bab keeps the browser's own
     * name, because a file is minted for the client that asked for the page.
     */
    const val DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/159.0.0.0 Safari/537.36"

    /**
     * What the browser saw when it loaded the post: the address it ended at, the
     * page's title, whether the post's own data was in it, and a note for the
     * settings row. There is no status code here on purpose - the page is read
     * from a browser that has already dealt with whatever TikTok asked it.
     */
    class Seen(
        val url: String,
        val title: String,
        val hasPost: Boolean,
        val size: Int,
        val text: String,
        /** What was loaded and what came back, in the words the diagnostics show. */
        val record: String = ""
    )

    const val HOME = "https://www.tiktok.com/"

    /** The one line the settings row shows for the last post Bab tried to read. */
    fun summary(record: String?): String? {
        val text = record?.takeIf { it.isNotBlank() } ?: return null
        val post = text.lines().firstOrNull { it.startsWith("post: ") } ?: return "Nothing was recorded"
        val cookies = text.lines().firstOrNull { it.startsWith("cookies: ") }
            ?.removePrefix("cookies: ")?.trim()
        return "Last TikTok post read: " + post.removePrefix("post: ").trim() +
            ", cookies " + (cookies ?: "unknown")
    }

    /**
     * Whether the page the browser landed on is TikTok's check rather than a
     * post: the post's data was not in it and the page says it wants to be sure
     * it is talking to a person.
     */
    fun askedForACheck(seen: Seen): Boolean {
        if (seen.hasPost) return false
        val text = (seen.title + " " + seen.text).lowercase()
        return text.contains("captcha") || text.contains("verify") || text.contains("challenge")
    }

    /**
     * The reason to show him when a page was loaded but no post came out of it.
     * A page that carried a reason of its own keeps it; a page that carried
     * nothing is told apart by TikTok's embed answer, so "asked for a check" and
     * "this post is not there" are never confused for one another.
     */
    fun why(seen: Seen?, read: Read?, exists: () -> Boolean): Read? {
        if (seen == null) return Read.Refused(NO_ANSWER)
        if (read is Read.Found) return read
        val refused = read as? Read.Refused
        if (refused != null && refused.reason != NOT_A_POST) return refused
        return Read.Refused(if (askedForACheck(seen) || exists()) CHECK else NOT_AVAILABLE)
    }

    /**
     * Asks TikTok's own embed answer whether the post exists. It answers for a
     * public post without cookies, so it tells a dead link apart from a page Bab
     * was not allowed to read: true when the post is there.
     */
    fun exists(url: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = Net.open(Urls.encodedRequest("https://www.tiktok.com/oembed?url=" + url))
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", DESKTOP)
            connection.setRequestProperty("Accept", "application/json")
            connection.connect()
            connection.responseCode in 200..299
        } catch (e: Exception) {
            false
        } finally {
            try {
                connection?.disconnect()
            } catch (ignored: Exception) {
                // already gone
            }
        }
    }

    private val postHost = Regex("^https?://([a-z0-9-]+\\.)*tiktok\\.com/", RegexOption.IGNORE_CASE)
    private val shortHost = Regex("^https?://(vt|vm)\\.tiktok\\.com/", RegexOption.IGNORE_CASE)
    private val script = Regex(
        "<script[^>]*id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val videoKey = Regex("_(\\d+)p_", RegexOption.IGNORE_CASE)

    fun isPost(url: String): Boolean = postHost.containsMatchIn(url) || shortHost.containsMatchIn(url)

    /** A short link has to be followed before its post can be read. */
    fun isShortLink(url: String): Boolean = shortHost.containsMatchIn(url)

    /** The post's own number, when the address carries one. */
    fun postId(url: String): String? =
        url.substringBefore('?').trimEnd('/').substringAfterLast('/').takeIf { it.all { c -> c.isDigit() } && it.length > 6 }

    /** What the page says the post offers, or why it cannot be read. */
    fun read(html: String, url: String = ""): Read {
        val data = pageData(html) ?: return Read.Refused(NOT_A_POST)
        return scope(data, url)
    }

    /**
     * The post read out of the JSON a browser handed over: the same page data,
     * taken from the page Bab itself loaded rather than from a raw response.
     */
    fun readJson(json: String, url: String = ""): Read {
        val data = MiniJson.parse(json) as? Map<String, Any?> ?: return Read.Refused(NOT_A_POST)
        return scope(data, url)
    }

    /** The post read out of page data that has already been parsed. */
    fun readData(data: Map<String, Any?>, url: String = ""): Read = scope(data, url)

    private fun scope(data: Map<String, Any?>, url: String): Read {
        val scope = MiniJson.at(data, "__DEFAULT_SCOPE__") ?: return Read.Refused(NOT_A_POST)
        val detail = scope["webapp.video-detail"] as? Map<*, *> ?: return Read.Refused(NOT_A_POST)
        val status = MiniJson.number(detail["statusCode"]) ?: 0.0
        if (status != 0.0) return Read.Refused(NOT_AVAILABLE)
        val item = MiniJson.at(detail, "itemInfo", "itemStruct") ?: return Read.Refused(NOT_A_POST)
        return Read.Found(post(item, url))
    }

    private fun pageData(html: String): Map<String, Any?>? {
        val body = script.find(html)?.groupValues?.get(1) ?: return null
        return MiniJson.parse(body) as? Map<String, Any?>
    }

    private fun post(item: Map<String, Any?>, url: String): Post {
        val video = item["video"] as? Map<*, *> ?: emptyMap<String, Any?>()
        val width = MiniJson.number(video["width"])?.toInt() ?: 0
        val height = MiniJson.number(video["height"])?.toInt() ?: 0
        val shortSide = if (width > 0 && height > 0) minOf(width, height) else maxOf(width, height)

        // The ladder the page lists, best first. This is the list he chooses
        // from, so it is the qualities rather than every address in the page.
        val ladder = ArrayList<Copy>()
        for (entry in MiniJson.list(video["bitrateInfo"])) {
            val play = MiniJson.at(entry, "PlayAddr") ?: continue
            val address = MiniJson.list(play["UrlList"]).firstNotNullOfOrNull { MiniJson.text(it) }
                ?.takeIf { it.isNotEmpty() } ?: continue
            val key = MiniJson.text(play["UrlKey"]) ?: ""
            ladder.add(Copy(quality(key, play, shortSide), address, qualityHeight(key, play, shortSide), false))
        }
        val clean = if (ladder.isEmpty()) {
            // No ladder: the copy the page itself plays is the post's own file,
            // served without a watermark.
            addresses(video["playAddr"]).map { Copy(quality("", null, shortSide), it, shortSide, false) }
        } else {
            ladder.sortedByDescending { it.height }
        }.distinctBy { it.url }

        // The copy behind the page's own download button, which carries the
        // watermark. Kept, named as it is, and never offered first.
        val marked = addresses(video["downloadAddr"])
            .map { Copy(WATERMARK, it, shortSide, true) }
            .distinctBy { it.url }

        val ordered = clean + marked

        return Post(
            copies = ordered,
            audio = audioOf(item),
            photos = photosOf(item),
            onlyWatermarked = ordered.isNotEmpty() && clean.isEmpty()
        )
    }

    /** The post's own sound: the same track, not a re-encode of the film. */
    private fun audioOf(item: Map<String, Any?>): String? {
        val music = item["music"] as? Map<*, *> ?: return null
        MiniJson.text(music["playUrl"])?.takeIf { it.isNotEmpty() }?.let { return it }
        return MiniJson.list(music["playUrl"]).firstNotNullOfOrNull { MiniJson.text(it)?.takeIf { a -> a.isNotEmpty() } }
    }

    /** A photo post's pictures, in the order the post shows them. */
    private fun photosOf(item: Map<String, Any?>): List<String> {
        val holder = (item["imagePost"] as? Map<*, *>) ?: (item["image_post_info"] as? Map<*, *>) ?: return emptyList()
        val out = ArrayList<String>()
        for (image in MiniJson.list(holder["images"])) {
            val display = (image as? Map<*, *>)?.let { it["displayImage"] ?: it["display_image"] }
            val address = addresses(display).firstOrNull() ?: continue
            out.add(address)
        }
        return out
    }

    /**
     * An address the page may write in any of its shapes: a string, a list of
     * strings or objects, or an object holding a list of them.
     */
    private fun addresses(value: Any?): List<String> {
        MiniJson.text(value)?.takeIf { it.isNotEmpty() }?.let { return listOf(it) }
        if (value is Map<*, *>) {
            val held = value["urlList"] ?: value["url_list"] ?: value["src"]
            return addresses(held)
        }
        val out = ArrayList<String>()
        for (entry in MiniJson.list(value)) {
            val address = MiniJson.text(entry)
                ?: MiniJson.text((entry as? Map<*, *>)?.get("src"))
            if (!address.isNullOrEmpty()) out.add(address)
        }
        return out
    }

    /**
     * How a copy is named to him. The page writes its qualities as
     * `bytevc1_1080p_1094429`, which reads as 1080p; anything else falls back to
     * the height the page declares.
     */
    private fun quality(key: String, play: Map<*, *>?, fallback: Int): String {
        val height = qualityHeight(key, play, fallback)
        return if (height > 0) height.toString() + "p" else "Original"
    }

    private fun qualityHeight(key: String, play: Map<*, *>?, fallback: Int): Int {
        videoKey.find(key)?.let { return it.groupValues[1].toIntOrNull() ?: fallback }
        val declared = MiniJson.number(play?.get("Height"))?.toInt() ?: 0
        if (declared > 0) return declared
        return fallback
    }
}
