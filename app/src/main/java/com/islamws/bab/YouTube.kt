package com.islamws.bab

/**
 * A YouTube video's sound.
 *
 * YouTube does not serve a file to a plain request. The player answer it gives a
 * browser carries no address for the sound until the page has run the challenge
 * program the page itself ships, and that program only produces its proof on
 * YouTube's own page. So the sound is read the way the page reads it: Bab loads
 * the page in a browser of its own, runs the page's program there, exchanges the
 * proof for a token, and asks the player for the sound with that token.
 *
 * Everything about the addresses, the client and the names lives here, so the
 * day YouTube changes them the fix is here and the tests beside it say what
 * broke.
 */
object YouTube {

    const val HOME = "https://www.youtube.com/"

    /**
     * Where the challenge's answer is exchanged for an integrity token. The
     * token is good for twelve hours, so it is asked for once and then a proof
     * is minted for each video without another round trip.
     */
    const val INTEGRITY =
        "https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/GenerateIT"

    /** The key and the request value the page's own client opens that exchange with. */
    const val INTEGRITY_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
    const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"

    /**
     * The client the player is asked as.
     *
     * The web client answers with an address for one muxed copy and streamed
     * pieces for everything else, which is a different protocol altogether. The
     * television and headset clients answer a plain request with a sign-in
     * check. This one answers with a plain address for every copy, the sound on
     * its own included, and it needs no account.
     */
    const val CLIENT = "ANDROID_TESTSUITE"
    const val CLIENT_VERSION = "1.9"
    const val CLIENT_NAME = "30"

    /** The sound track taken: AAC in an MP4 container, which is an m4a as served. */
    const val AAC = 140
    const val AAC_LOW = 139

    /**
     * The name the page is asked with. The desktop page is the one that carries
     * the challenge program in it, and the browser reads the same page the way
     * he would read it; nothing else about the browser changes.
     */
    const val DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/159.0.0.0 Safari/537.36"

    /** The one line said when the video could not be read at all. */
    const val NOT_READ = "YouTube did not send this video, so Bab could not read it"

    /** What the player named as the sound on offer. */
    class Sound(
        val url: String,
        val mime: String,
        val size: Long,
        val title: String,
        val author: String,
        val seconds: Int
    )

    private val ID = Regex("^[A-Za-z0-9_-]{11}$")

    /** Whether this address is a YouTube video rather than a channel or a list. */
    fun isVideo(url: String): Boolean = videoId(url) != null

    /**
     * The video's own eleven characters, when the address carries them.
     *
     * A watch address carries them in `v`, the short address in its path, and a
     * short or embedded or live address in its first path piece. A list on its
     * own carries no video, so it is not one.
     */
    fun videoId(url: String): String? {
        val text = url.trim()
        if (text.isEmpty()) return null
        val withoutScheme = text.substringAfter("://", text)
        val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@').substringBefore(':').lowercase()
        val path = withoutScheme.substringAfter('/', "")
        if (host.isEmpty()) return null
        val id = when {
            host == "youtu.be" || host.endsWith(".youtu.be") ->
                path.substringBefore('/').substringBefore('?')
            host == "youtube.com" || host.endsWith(".youtube.com") ->
                if (path.startsWith("watch")) queryValue(withoutScheme, "v")
                else {
                    val piece = path.substringBefore('?').trimStart('/').substringBefore('/')
                    val rest = path.substringBefore('?').trimStart('/').substringAfter('/', "")
                    if (piece in listOf("shorts", "embed", "live", "v", "e")) rest.substringBefore('/')
                    else null
                }
            else -> null
        }
        return id?.takeIf { ID.matches(it) }
    }

    private fun queryValue(address: String, key: String): String? {
        val query = address.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        return query.split('&').firstOrNull { it.substringBefore('=') == key }?.substringAfter('=', "")
    }

    /**
     * The name the sound is saved under: the video's own title, with the
     * characters a file name cannot hold replaced rather than dropped, and the
     * video's number standing in when the player named no title.
     */
    fun fileName(title: String?, id: String, extension: String = ".m4a"): String {
        var name = (title ?: "").trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.', ' ')
        if (name.length > 80) name = name.take(80).trim().trim('.', ' ')
        if (name.isEmpty()) name = id
        return name + extension
    }

    /** What the sound is, in the words the shade and the toast use. */
    fun detail(sound: Sound): String {
        val parts = ArrayList<String>()
        parts.add(if (sound.mime.contains("mp4")) "m4a" else "sound")
        if (sound.size > 0) parts.add(JobText.size(sound.size))
        if (sound.seconds > 0) parts.add(clock(sound.seconds))
        return parts.joinToString(" · ")
    }

    /**
     * What was asked of YouTube and what came back, one line per player, so a
     * refusal on his phone is diagnosable from the record instead of from the
     * one sentence the toast could hold.
     */
    fun record(id: String, look: YouTubeWeb.Look): String {
        val lines = ArrayList<String>()
        lines.add("video: " + id)
        if (look.page.isNotBlank()) lines.add("page: " + look.page)
        lines.add("stopped at: " + look.step)
        look.tried.forEach { one ->
            lines.add(
                "player " + one.client + ": " + one.status +
                    (if (one.reason.isBlank()) "" else " - " + one.reason)
            )
        }
        val sound = look.sound
        lines.add(
            if (sound == null) "sound: none"
            else "sound: " + sound.mime + ", " + sound.size + " bytes, " + sound.title
        )
        return lines.joinToString("\n")
    }

    /** The one line the settings row shows for the last video Bab tried to read. */
    fun summary(text: String?): String? {
        val record = text?.takeIf { it.isNotBlank() } ?: return null
        val sound = record.lines().firstOrNull { it.startsWith("sound: ") }
        if (sound != null && sound != "sound: none") return "Last YouTube video read: the sound was found"
        val first = record.lines().firstOrNull { it.startsWith("player ") }
        return "Last YouTube video read: " + (first?.removePrefix("player ") ?: "nothing was recorded")
    }

    /** A length as minutes and seconds, the way a video's length reads. */
    fun clock(seconds: Int): String {
        if (seconds <= 0) return "0:00"
        val minutes = seconds / 60
        val rest = seconds % 60
        return if (minutes >= 60) {
            val hours = minutes / 60
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes % 60, rest)
        } else {
            String.format(java.util.Locale.US, "%d:%02d", minutes, rest)
        }
    }
}
