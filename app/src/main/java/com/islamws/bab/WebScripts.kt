package com.islamws.bab

/**
 * The two pieces of JavaScript Bab runs in a page: pulling the article out for
 * reader mode, and forcing a dark page when the WebView is too old to do it
 * properly itself.
 */
object WebScripts {

    /** Returns a JSON string: {"title": "...", "html": "..."} or null. */
    val READER_JS: String = """
        (function () {
          function textLen(el) { return (el.innerText || '').length; }
          function score(el) {
            var links = el.querySelectorAll('a');
            var linkLen = 0;
            for (var i = 0; i < links.length; i++) { linkLen += (links[i].innerText || '').length; }
            var paras = el.querySelectorAll('p').length;
            return textLen(el) - linkLen * 1.5 + paras * 25;
          }
          var nodes = document.querySelectorAll('article, main, [role=main], [itemprop=articleBody], .post, .article, .entry-content, .post-content, #content, .content, div');
          var best = null, bestScore = 0;
          for (var i = 0; i < nodes.length; i++) {
            var el = nodes[i];
            if (textLen(el) < 300) continue;
            if (el.querySelectorAll('p').length < 2) continue;
            var s = score(el);
            if (s > bestScore) { bestScore = s; best = el; }
          }
          if (!best) best = document.body;
          if (!best) return null;
          var junk = best.querySelectorAll('script, style, nav, aside, form, iframe, button, footer, header, .ad, .ads, .share, .social, [aria-hidden=true]');
          for (var j = 0; j < junk.length; j++) {
            if (junk[j].parentNode) { junk[j].parentNode.removeChild(junk[j]); }
          }
          var title = document.title || '';
          var meta = document.querySelector('meta[property="og:title"]');
          if (meta && meta.content) { title = meta.content; }
          var html = best.innerHTML || '';
          if (html.length < 200) return null;
          return JSON.stringify({ title: title, html: html });
        })();
    """.trimIndent()

    /**
     * Reports a long press on a link back to the app. A page owns its own touch
     * handling, so the app cannot see the press from outside; this listens
     * inside the page, waits for a finger that stays put, and then hands the
     * link over. Releasing the finger after that press is swallowed so the page
     * does not also navigate away from the menu.
     */
    val LONGPRESS_JS: String = """
        (function () {
          if (window.__babLinkPress) { return; }
          window.__babLinkPress = true;
          var timer = null, fired = false;
          function anchorOf(node) {
            var el = node;
            while (el && el.nodeType === 1 && el.tagName !== 'A') { el = el.parentNode; }
            return (el && el.tagName === 'A') ? el : null;
          }
          function clear() { if (timer) { clearTimeout(timer); timer = null; } }
          document.addEventListener('touchstart', function (e) {
            if (e.touches && e.touches.length > 1) { clear(); return; }
            var a = anchorOf(e.target);
            if (!a || !a.href) { return; }
            fired = false;
            clear();
            timer = setTimeout(function () {
              fired = true;
              try { BabLink.longPress(a.href, (a.textContent || '').trim()); } catch (err) {}
            }, 550);
          }, true);
          document.addEventListener('touchmove', function () { clear(); }, true);
          document.addEventListener('touchcancel', function () { clear(); fired = false; }, true);
          document.addEventListener('touchend', function (e) {
            clear();
            if (fired) {
              fired = false;
              e.preventDefault();
              e.stopPropagation();
            }
          }, true);
          document.addEventListener('contextmenu', function (e) {
            var a = anchorOf(e.target);
            if (!a || !a.href) { return; }
            e.preventDefault();
            try { BabLink.longPress(a.href, (a.textContent || '').trim()); } catch (err) {}
          }, true);
        })();
    """.trimIndent()

    /** Takes the forced dark style back off, for when night mode is turned off. */
    val UNDARK_JS: String = """
        (function () {
          var style = document.getElementById('__bab_dark');
          if (style && style.parentNode) { style.parentNode.removeChild(style); }
          window.__babDark = false;
        })();
    """.trimIndent()

    /** Last resort dark mode for pages the WebView cannot darken by itself. */
    val DARK_JS: String = """
        (function () {
          if (window.__babDark) { return; }
          window.__babDark = true;
          var style = document.createElement('style');
          style.setAttribute('id', '__bab_dark');
          style.textContent = 'html{background:#121212 !important;color-scheme:dark !important}' +
            'body{background:#121212 !important;color:#e6e1e5 !important}' +
            'p,span,div,li,td,h1,h2,h3,h4,h5,h6,strong,em{color:#e6e1e5 !important}' +
            'a,a *{color:#d0bcff !important}' +
            'img,video,picture,canvas,svg{filter:none !important}' +
            'input,textarea,select{background:#1e1e1e !important;color:#e6e1e5 !important;border-color:#3a3a3a !important}' +
            'header,nav,footer,aside{background:#1a1a1a !important}';
          (document.head || document.documentElement).appendChild(style);
        })();
    """.trimIndent()

    /**
     * Makes a page lay itself out as it would on a laptop. Some sites read the
     * user agent, some also read the viewport width, so the meta tag is
     * rewritten to a desktop width and kept that way.
     */
    val DESKTOP_JS: String = """
        (function () {
          var width = 'width=1280';
          var meta = document.querySelector('meta[name=viewport]');
          if (!meta) {
            meta = document.createElement('meta');
            meta.setAttribute('name', 'viewport');
            (document.head || document.documentElement).appendChild(meta);
          }
          if (meta.getAttribute('content') !== width) { meta.setAttribute('content', width); }
        })();
    """.trimIndent()

    /** Wraps the extracted article in something readable. */
    fun readerPage(title: String, bodyHtml: String, size: Int): String {
        val safeTitle = title.replace("<", "&lt;")
        return """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              :root { color-scheme: dark; }
              body { margin: 0; padding: 18px 20px 60px; background: #121212; color: #e6e1e5;
                     font-family: -apple-system, "Roboto", sans-serif; font-size: ${size}px; line-height: 1.62; }
              h1 { font-size: ${size + 8}px; line-height: 1.3; margin: 0 0 18px; }
              h2, h3 { line-height: 1.35; margin: 26px 0 10px; }
              p { margin: 0 0 16px; }
              a { color: #d0bcff; }
              img, video { max-width: 100%; height: auto; border-radius: 10px; }
              figure { margin: 20px 0; }
              figcaption { font-size: ${size - 3}px; color: #b3afba; }
              pre, code { background: #1e1e1e; border-radius: 8px; padding: 2px 6px; font-size: ${size - 2}px; }
              blockquote { border-left: 3px solid #d0bcff; margin: 16px 0; padding: 2px 14px; color: #cfc9d6; }
              table { max-width: 100%; }
            </style>
            </head><body>
            <h1>$safeTitle</h1>
            $bodyHtml
            </body></html>
        """.trimIndent()
    }
}
