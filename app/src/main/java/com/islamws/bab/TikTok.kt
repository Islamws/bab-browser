package com.islamws.bab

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

    private val postHost = Regex("^https?://([a-z0-9-]+\\.)*tiktok\\.com/", RegexOption.IGNORE_CASE)
    private val shortHost = Regex("^https?://(vt|vm)\\.tiktok\\.com/", RegexOption.IGNORE_CASE)
    private val script = Regex(
        "<script[^>]*id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val videoKey = Regex("^[a-z0-9]+_(\\d+)p_(\\d+)$", RegexOption.IGNORE_CASE)

    fun isPost(url: String): Boolean = postHost.containsMatchIn(url) || shortHost.containsMatchIn(url)

    /** A short link has to be followed before its post can be read. */
    fun isShortLink(url: String): Boolean = shortHost.containsMatchIn(url)

    /** The post's own number, when the address carries one. */
    fun postId(url: String): String? =
        url.substringBefore('?').trimEnd('/').substringAfterLast('/').takeIf { it.all { c -> c.isDigit() } && it.length > 6 }

    /** What the page says the post offers, or why it cannot be read. */
    fun read(html: String, url: String = ""): Read {
        val data = pageData(html) ?: return Read.Refused(NOT_A_POST)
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
