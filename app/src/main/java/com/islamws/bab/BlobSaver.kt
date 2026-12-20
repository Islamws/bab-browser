package com.islamws.bab

/**
 * A file a page builds in JavaScript.
 *
 * A blob: address lives only inside the page that made it: nothing outside can
 * fetch it, and a site that builds a file in the page hands over nothing else.
 * So the page is asked to read its own blob and pass the bytes out a piece at a
 * time; Bab writes them to a file it owns and saves that where every other
 * download lands.
 *
 * The rules about what the file is called and how big it may be live here, on
 * their own, so they can be checked without a browser.
 */
object BlobSaver {

    /** The most a blob may be. Past this he is told why, rather than left with nothing. */
    const val MAX_BYTES = 512L * 1024 * 1024

    /**
     * The name the file is saved under. A page's download name is the only name
     * a blob has; when it carries no ending, one is taken from the type the page
     * gave the blob, and only when there is neither does it stay as it is.
     */
    fun name(fromPage: String?, type: String?): String {
        val clean = (fromPage ?: "")
            .substringAfterLast('/')
            .substringBefore('?')
            .replace(Regex("[\\\\:*?\"<>|\\u0000-\\u001f]"), " ")
            .trim()
            .take(120)
        val base = clean.ifBlank { "download" }
        if (base.substringAfterLast('.', "").length in 1..5 && base.contains('.')) return base
        return base + endingFor(type)
    }

    /** The ending a file of this type should have. */
    fun endingFor(type: String?): String {
        val t = (type ?: "").lowercase().substringBefore(';').trim()
        return when {
            t.isEmpty() -> ".bin"
            t.contains("pdf") -> ".pdf"
            t.startsWith("video/mp4") -> ".mp4"
            t.startsWith("video/webm") -> ".webm"
            t.startsWith("video/quicktime") -> ".mov"
            t.startsWith("video/") -> ".mp4"
            t.startsWith("audio/mpeg") -> ".mp3"
            t.startsWith("audio/mp4") -> ".m4a"
            t.startsWith("audio/") -> ".m4a"
            t.startsWith("image/png") -> ".png"
            t.startsWith("image/jpeg") -> ".jpg"
            t.startsWith("image/webp") -> ".webp"
            t.startsWith("image/gif") -> ".gif"
            t.startsWith("image/") -> ".png"
            t.contains("zip") -> ".zip"
            t.contains("json") -> ".json"
            t.startsWith("text/csv") -> ".csv"
            t.startsWith("text/") -> ".txt"
            else -> ".bin"
        }
    }

    /** True when the blob is small enough to be carried out of the page. */
    fun fits(size: Long): Boolean = size <= 0 || size <= MAX_BYTES

    /** What the row says when a blob is too big to take. */
    fun tooBigNote(size: Long): String {
        val mb = if (size > 0) " (" + (size / (1024 * 1024)) + " MB)" else ""
        return "Too large to take from the page" + mb + ". Open the site in a browser that saves it."
    }

    /**
     * Runs inside the page. It reports a blob link he tapped, and reads a blob
     * back out in pieces when Bab asks for it. Every call into Bab is wrapped:
     * a page that has lost its bridge must not throw into the page's own code.
     */
    val GRAB_JS: String = """
(function () {
  if (window.__babBlobGrab) { return; }
  function b64(bytes) {
    var out = '';
    var step = 8192;
    for (var i = 0; i < bytes.length; i += step) {
      out += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
    }
    return btoa(out);
  }
  window.__babBlobGrab = function (id, url, limit) {
    function fail(why) { try { BabBlob.failed(id, String(why)); } catch (e) {} }
    try {
      fetch(url).then(function (r) {
        var size = 0;
        var type = '';
        try { size = Number(r.headers.get('content-length') || 0); } catch (e) {}
        try { type = r.headers.get('content-type') || ''; } catch (e) {}
        try { BabBlob.begin(id, size, type); } catch (e) {}
        if (!r.body || !r.body.getReader) {
          return r.arrayBuffer().then(function (buf) {
            var all = new Uint8Array(buf);
            try { BabBlob.chunk(id, b64(all), all.length); } catch (e) {}
            try { BabBlob.finish(id); } catch (e) {}
          });
        }
        var reader = r.body.getReader();
        var sent = 0;
        function pump() {
          reader.read().then(function (step) {
            if (step.done) { try { BabBlob.finish(id); } catch (e) {} return; }
            sent += step.value.length;
            if (sent > limit) {
              try { BabBlob.tooBig(id); } catch (e) {}
              try { reader.cancel(); } catch (e) {}
              return;
            }
            try { BabBlob.chunk(id, b64(step.value), step.value.length); } catch (e) {}
            pump();
          }).catch(fail);
        }
        pump();
      }).catch(fail);
    } catch (e) { fail(e); }
  };
  document.addEventListener('click', function (ev) {
    try {
      var node = ev.target;
      var a = node && node.closest ? node.closest('a[href]') : null;
      if (!a) { return; }
      var href = a.getAttribute('href') || '';
      if (href.indexOf('blob:') !== 0) { return; }
      ev.preventDefault();
      BabBlob.link(href, a.getAttribute('download') || a.textContent || '');
    } catch (e) {}
  }, true);
})();
    """.trimIndent()
}
