package com.islamws.bab

/**
 * On YouTube, a video that has an Arabic audio track - the owner's own, or
 * YouTube's automatic dubbing - is switched to it once when it starts. Only
 * when he turned it on in Settings. If he picks another track himself
 * afterwards, that video is left alone.
 *
 * It asks YouTube's own player for its tracks, the same ones its gear menu
 * lists. A track is known as Arabic by its language code ("ar", "ar-EG",
 * "ar.4" ...) or by its name, in English or in Arabic. Anything the player
 * does not answer is left as it is.
 */
object YouTubeAudio {

    val ORIGINS: Set<String> = setOf(
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://youtube.com"
    )

    val SCRIPT: String = """
        (function () {
          if (window.__babArabicAudio) { return; }
          window.__babArabicAudio = true;
          var done = {};

          function videoId() {
            var m = /[?&]v=([\w-]{6,})/.exec(location.search) || /\/shorts\/([\w-]{6,})/.exec(location.pathname);
            return m ? m[1] : null;
          }

          // Every word a track carries, a level or two down: YouTube's field
          // names change, the language code and the name it shows do not.
          function words(track) {
            var out = [];
            function walk(o, depth) {
              if (o == null || depth > 2) { return; }
              if (typeof o === 'string') { out.push(o); return; }
              if (typeof o !== 'object') { return; }
              for (var k in o) {
                var v;
                try { v = o[k]; } catch (e) { continue; }
                if (typeof v === 'function') { continue; }
                walk(v, depth + 1);
              }
            }
            walk(track, 0);
            return out;
          }

          function isArabic(track) {
            var w = words(track);
            for (var i = 0; i < w.length; i++) {
              var s = w[i];
              if (/^ar([-_.][\w.-]*)?$/i.test(s)) { return true; }
              if (/\bArabic\b|العربية|عربي/i.test(s)) { return true; }
            }
            return false;
          }

          function same(a, b) {
            try { return JSON.stringify(words(a)) === JSON.stringify(words(b)); } catch (e) { return false; }
          }

          function tick() {
            try {
              var id = videoId();
              if (!id || done[id]) { return; }
              var player = document.getElementById('movie_player');
              if (!player || typeof player.getAvailableAudioTracks !== 'function') { return; }
              var tracks = player.getAvailableAudioTracks() || [];
              if (!tracks.length) { return; }
              done[id] = true;
              var arabic = null;
              for (var i = 0; i < tracks.length; i++) { if (isArabic(tracks[i])) { arabic = tracks[i]; break; } }
              if (!arabic || typeof player.setAudioTrack !== 'function') { return; }
              var now = typeof player.getAudioTrack === 'function' ? player.getAudioTrack() : null;
              if (now && (isArabic(now) || same(now, arabic))) { return; }
              player.setAudioTrack(arabic);
            } catch (e) {}
          }

          setInterval(tick, 1500);
        })();
    """.trimIndent()
}
