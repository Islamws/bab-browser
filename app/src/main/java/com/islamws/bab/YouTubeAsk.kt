package com.islamws.bab

import android.app.Activity
import android.os.Handler
import android.os.Looper

/**
 * What Bab does with a YouTube address: it reads the video's sound in the
 * page's own browser, says what it found, and queues it when he takes it.
 *
 * The reading takes as long as the page's own challenge takes, so it runs on
 * the page and the screen only hears the answer. One read at a time: a second
 * tap while a read is running is the same read, not another one.
 *
 * Every read is written down, whether it worked or not: a refusal on his phone
 * is only diagnosable from what the players actually said.
 */
object YouTubeAsk {

    private val reading = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Reads the video at this address and offers what the players named. */
    fun offer(activity: Activity, url: String) {
        val id = YouTube.videoId(url)
        if (id == null) {
            say(activity, YouTube.NOT_READ)
            return
        }
        if (!reading.compareAndSet(false, true)) return
        say(activity, "Reading the video…")
        YouTubeWeb.read(activity, id) { look ->
            reading.set(false)
            Prefs.youtubeLast = YouTube.record(id, look)
            val sound = look.sound
            if (sound == null) {
                say(activity, why(look))
                return@read
            }
            val sheet = Panel.sheet(activity)
            sheet.title(sound.title.ifBlank { "This video" })
            sheet.row("Sound", YouTube.detail(sound), "m4a") { queue(activity, id, sound) }
            sheet.show()
        }
    }

    /** Queues the sound with the page it came from, so the request is one the server serves. */
    fun queue(activity: Activity, id: String, sound: YouTube.Sound): String? {
        val trouble = try {
            DownloadService.enqueue(
                activity,
                sound.url,
                YouTube.fileName(sound.title, id),
                sound.mime,
                sound.size,
                "https://www.youtube.com/watch?v=" + id,
                Prefs.pageAgent.takeIf { it.isNotBlank() }
            )
        } catch (e: Throwable) {
            CrashLog.record(activity, "queueing a YouTube sound", e)
            e.message ?: e.javaClass.simpleName
        }
        say(activity, trouble ?: "Saving the sound of " + sound.title.take(60).ifBlank { "this video" })
        return trouble
    }

    /**
     * Why a read came back with nothing, in the words he can act on: what the
     * players said, and how many were asked, rather than one flat refusal that
     * hides whether the video is gone, blocked, or simply refused to Bab.
     */
    fun why(look: YouTubeWeb.Look): String {
        val problem = look.problem?.takeIf { it.isNotBlank() }
        val players = look.tried
        if (players.isNotEmpty()) {
            val said = players.firstOrNull { it.reason.isNotBlank() && it.status != "OK" }
            val reason = said?.reason ?: problem ?: return YouTube.NOT_READ
            val words = when {
                reason.contains("robot", true) || reason.contains("not a bot", true) ||
                    reason.contains("sign in to confirm", true) ->
                    "YouTube asked Bab to prove it is not a robot"
                reason.contains("not available", true) ->
                    "YouTube says this video is not available to Bab's players"
                reason.contains("country", true) -> "YouTube does not show this video in your country"
                reason.contains("age", true) -> "This video needs an age check, which Bab cannot pass"
                reason.contains("live", true) || reason.contains("premiere", true) ->
                    "This is a live stream, which Bab cannot save yet"
                reason.contains("owner", true) ->
                    "The video's owner does not allow it to be played outside YouTube"
                else -> reason
            }
            val count = if (players.size == 1) "1 player tried" else players.size.toString() + " players tried"
            return words + " (" + count + ")"
        }
        if (problem == null) return YouTube.NOT_READ
        return when {
            problem.contains("in time", true) -> "YouTube took too long to answer, so the sound was not read"
            problem.contains("challenge", true) -> "The YouTube page carried no challenge, so the sound was not read"
            look.step == "page" -> "The YouTube page did not load, so the video could not be read"
            else -> "The sound could not be read: " + problem
        }
    }

    private fun say(activity: Activity, text: String) {
        Handler(Looper.getMainLooper()).post {
            try {
                android.widget.Toast.makeText(activity, Lang.t(text), android.widget.Toast.LENGTH_LONG).show()
            } catch (e: Throwable) {
                // The screen is gone; the words were for it anyway.
            }
        }
    }
}
