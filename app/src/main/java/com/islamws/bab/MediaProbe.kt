package com.islamws.bab

/**
 * What a page's own media element is doing, asked in the page and answered in
 * plain text.
 *
 * A WebView gives no other way to know: there is no media callback, so the page
 * is asked. The answer decides whether a notification exists at all, so the
 * parser is strict: anything it cannot read is "nothing is playing", never a
 * guess that keeps a notification alive.
 */
object MediaProbe {

    class State(
        val playing: Boolean,
        val muted: Boolean,
        val position: Long,
        val duration: Long,
        val title: String,
        val artwork: String?,
        val host: String
    )

    /** Asked of every tab while Bab is in front, once a second. */
    const val JS = """(function(){
  var els = document.querySelectorAll('video,audio');
  var best = null;
  for (var i=0;i<els.length;i++){ var m=els[i]; if(!m.paused && !m.muted && m.readyState>0){ best=m; break; } }
  if(!best){ for (var i=0;i<els.length;i++){ var m=els[i]; if(!m.paused){ best=m; break; } } }
  if(!best){ return JSON.stringify({playing:false}); }
  var title = document.title || '';
  var og = document.querySelector('meta[property="og:title"]');
  if (og && og.content) { title = og.content; }
  var art = document.querySelector('meta[property="og:image"]');
  var icon = document.querySelector('link[rel~="icon"]');
  return JSON.stringify({
    playing: !best.paused,
    muted: !!best.muted,
    position: Math.round((best.currentTime||0)*1000),
    duration: Math.round((best.duration||0)*1000),
    title: title.slice(0,140),
    artwork: art ? art.content : (icon ? icon.href : ''),
    host: location.hostname
  });
})()"""

    const val PAUSE = """(function(){var e=document.querySelectorAll('video,audio');
for(var i=0;i<e.length;i++){ if(!e[i].paused){ e[i].pause(); } } return 'ok';})()"""

    const val PLAY = """(function(){var e=document.querySelectorAll('video,audio');
for(var i=0;i<e.length;i++){ if(e[i].paused){ var p=e[i].play(); if(p&&p.catch){p.catch(function(){});} } } return 'ok';})()"""

    const val STOP = """(function(){var e=document.querySelectorAll('video,audio');
for(var i=0;i<e.length;i++){ try{ e[i].pause(); e[i].currentTime=0; }catch(x){} } return 'ok';})()"""

    fun seekBy(millis: Long): String =
        "(function(){var e=document.querySelectorAll('video,audio');" +
            "for(var i=0;i<e.length;i++){var m=e[i];var d=" + millis + "/1000;" +
            "try{m.currentTime=Math.max(0,Math.min(m.duration||0,m.currentTime+d));}catch(x){}} return 'ok';})()"

    /** The page's answer, or null when it is not an answer at all. */
    fun parse(raw: String?): State? {
        if (raw.isNullOrBlank()) return null
        val text = raw.trim().removeSurrounding("\"")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
        if (!text.contains("playing")) return null
        val playing = bool(text, "playing") ?: return null
        return State(
            playing = playing,
            muted = bool(text, "muted") ?: false,
            position = number(text, "position") ?: 0L,
            duration = number(text, "duration") ?: 0L,
            title = string(text, "title").orEmpty(),
            artwork = string(text, "artwork")?.takeIf { it.isNotBlank() },
            host = string(text, "host").orEmpty()
        )
    }

    private fun bool(text: String, key: String): Boolean? {
        val match = Regex("\"" + key + "\"\\s*:\\s*(true|false)").find(text) ?: return null
        return match.groupValues[1] == "true"
    }

    private fun number(text: String, key: String): Long? =
        Regex("\"" + key + "\"\\s*:\\s*(-?\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()

    private fun string(text: String, key: String): String? =
        Regex("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(text)?.groupValues?.get(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\/", "/")
}
