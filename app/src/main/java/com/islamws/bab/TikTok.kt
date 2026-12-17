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

    /** A post page as it arrived, with the address it ended at and the cookies it set. */
    class Page(
        val url: String,
        val html: String,
        val cookie: String?,
        val code: Int,
        /** What was asked and what came back, in the words the diagnostics show. */
        val record: String = ""
    )

    const val HOME = "https://www.tiktok.com/"

    /**
     * The headers a desktop Chrome puts on a page it is navigating to. A bot
     * check keys on these being absent, because a bare HTTP client looks exactly
     * like a client with nothing to declare.
     */
    private val browserHeaders = linkedMapOf(
        "User-Agent" to DESKTOP,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
        "Accept-Language" to "en-US,en;q=0.9",
        "sec-ch-ua" to "\"Chromium\";v=\"159\", \"Google Chrome\";v=\"159\", \"Not-A.Brand\";v=\"24\"",
        "sec-ch-ua-mobile" to "?0",
        "sec-ch-ua-platform" to "\"Windows\"",
        "Sec-Fetch-Site" to "none",
        "Sec-Fetch-Mode" to "navigate",
        "Sec-Fetch-User" to "?1",
        "Sec-Fetch-Dest" to "document",
        "Upgrade-Insecure-Requests" to "1"
    )

    /** One answer, with the address it ended at. */
    private class Answer(val url: String, val code: Int, val body: String)

    /**
     * Asks TikTok for the post, following a short link first: a vt. or vm.
     * address answers with a redirect and an empty body, so a fetch that stops
     * there has nothing to read. The cookies the page sets are kept, because
     * the media servers ask for them before they will serve the film.
     *
     * The front page is asked for first with the same client. A client that has
     * never touched tiktok.com can be challenged before it holds any cookie at
     * all, so the cookies are warmed before the post is asked for.
     */
    fun fetch(url: String, cookie: String?): Page? {
        val jar = CookieJar(cookie)
        val record = StringBuilder()
        record.append("headers sent: ").append(browserHeaders.keys.joinToString(", ")).append('\n')
        ask(HOME, jar, record, "front page")
        val answer = ask(url, jar, record, "post page") ?: return null
        val cookies = jar.header()
        record.append("cookies after: ").append(if (cookies.isNullOrBlank()) "none" else jar.names().joinToString(", ")).append('\n')
        val head = answer.body.trim().take(240).replace(Regex("\\s+"), " ")
        record.append("answer: ").append(if (head.isEmpty()) "(empty body)" else head)
        return Page(answer.url, answer.body, cookies ?: cookie, answer.code, record.toString())
    }

    /** One request, its cookies folded into the jar and its answer written down. */
    private fun ask(url: String, jar: CookieJar, record: StringBuilder, what: String): Answer? {
        var connection: HttpURLConnection? = null
        return try {
            connection = Net.open(Urls.encodedRequest(url)).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
            }
            browserHeaders.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            jar.header()?.let { connection.setRequestProperty("Cookie", it) }
            connection.connect()
            val code = connection.responseCode
            val body = try {
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (e: Exception) {
                ""
            }
            // The page's own cookies, which the media servers ask for before
            // they will serve the film. Read by name rather than by one spelling
            // of the header, because the casing is not guaranteed.
            val setCookies = connection.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value ?: emptyList() }
            jar.absorb(setCookies)
            val ended = connection.url?.toString() ?: url
            record.append(what).append(": ").append(code)
            if (ended != url) record.append(" at ").append(ended)
            record.append(", cookies ").append(if (jar.isEmpty()) "none" else jar.names().joinToString(","))
            record.append('\n')
            Answer(ended, code, body)
        } catch (e: Exception) {
            record.append(what).append(": ").append(e.javaClass.simpleName).append('\n')
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (ignored: Exception) {
                // already gone
            }
        }
    }

    /** The one line the settings row shows for the last post Bab tried to read. */
    fun summary(record: String?): String? {
        val text = record?.takeIf { it.isNotBlank() } ?: return null
        val post = text.lines().firstOrNull { it.startsWith("post page: ") } ?: return "Nothing was recorded"
        val code = post.removePrefix("post page: ").substringBefore(' ').substringBefore(',')
        val cookies = text.lines().firstOrNull { it.startsWith("cookies after: ") }
            ?.removePrefix("cookies after: ")?.trim()
        return "Last TikTok post read: answer " + code + ", cookies " + (cookies ?: "unknown")
    }

    /**
     * Whether the page that came back is TikTok's check rather than a post: a
     * refusal, or a page that says it wants to be sure it is talking to a person.
     */
    fun askedForACheck(page: Page): Boolean {
        if (page.code == 403 || page.code == 429) return true
        if (page.html.isEmpty()) return false
        if (page.html.contains("__UNIVERSAL_DATA_FOR_REHYDRATION__")) return false
        val text = page.html.lowercase()
        return text.contains("captcha") || text.contains("verify") || text.contains("challenge")
    }

    /**
     * The reason to show him when a page was fetched but no post came out of it.
     * A page that carried a reason of its own keeps it; a page that carried
     * nothing is told apart by TikTok's embed answer, so "asked for a check" and
     * "this post is not there" are never confused for one another.
     */
    fun why(page: Page?, read: Read?, exists: () -> Boolean): Read? {
        if (page == null) return Read.Refused(NO_ANSWER)
        if (read is Read.Found) return read
        val refused = read as? Read.Refused
        if (refused != null && refused.reason != NOT_A_POST) return refused
        return Read.Refused(if (askedForACheck(page) || exists()) CHECK else NOT_AVAILABLE)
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
