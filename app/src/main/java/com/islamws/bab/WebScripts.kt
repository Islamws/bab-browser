package com.islamws.bab

/**
 * The two pieces of JavaScript Bab runs in a page: pulling the article out for
 * reader mode, and forcing a dark page when the WebView is too old to do it
 * properly itself.
 */
object WebScripts {

    /**
     * Tells Bab, on touchstart, that the finger landed inside something
     * scrolled down that is not the page itself: a drawer, a list, a shadow
     * DOM panel, or a frame scrolled within. Bab then lets that pull scroll it
     * back up instead of reloading (see wirePull). Runs in every frame.
     */
    val PULL_GUARD_JS: String = """
        (function () {
          if (window.__babPullGuard) return;
          window.__babPullGuard = true;
          var top = window === window.top;
          function scrolledInside(el) {
            if (!(el instanceof Element)) return false;
            if (top && (el === document.documentElement || el === document.body)) return false;
            if (el.scrollTop <= 0 || el.scrollHeight <= el.clientHeight + 1) return false;
            var o = getComputedStyle(el).overflowY;
            return o === 'auto' || o === 'scroll' || o === 'overlay';
          }
          addEventListener('touchstart', function (e) {
            try {
              if (typeof BabPull === 'undefined') return;
              var path = e.composedPath ? e.composedPath() : [];
              for (var i = 0; i < path.length; i++) {
                if (scrolledInside(path[i])) { BabPull.postMessage('1'); return; }
              }
              if (!top) {
                var s = document.scrollingElement;
                if (s && s.scrollTop > 0) BabPull.postMessage('1');
              }
            } catch (x) {}
          }, { capture: true, passive: true });
        })();
    """.trimIndent()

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
     * Fills a login form from the saved entry for this site, and offers to save
     * one when a form with a password in it is submitted. It talks to the app
     * over the BabPass message channel; the app answers only the top page of
     * the https site the tab is on, judged from the sender the WebView reports,
     * never from anything the page says about itself.
     */
    val PASSWORDS_JS: String = """
        (function () {
          if (window.__babPasswords) { return; }
          if (typeof BabPass === 'undefined' || !BabPass.postMessage) { return; }
          if (location.protocol !== 'https:') { return; }
          window.__babPasswords = true;
          var saved = null;
          function passwordFields() {
            return document.querySelectorAll('input[type=password]');
          }
          function userField(form) {
            return form.querySelector('input[type=email]') ||
                   form.querySelector('input[type=text]') ||
                   form.querySelector('input[name*=user]') ||
                   form.querySelector('input[name*=email]') ||
                   form.querySelector('input[name*=login]');
          }
          function put(data) {
            var fields = passwordFields();
            if (!fields.length || !data || !data.password) { return; }
            var pass = fields[0];
            var form = pass.form || document;
            var user = userField(form);
            if (user && !user.value && data.user) {
              user.value = data.user;
              user.dispatchEvent(new Event('input', { bubbles: true }));
            }
            if (!pass.value) {
              pass.value = data.password;
              pass.dispatchEvent(new Event('input', { bubbles: true }));
            }
          }
          BabPass.onmessage = function (event) {
            try { saved = JSON.parse(event.data); } catch (e) { return; }
            put(saved);
          };
          function fill() {
            if (!passwordFields().length) { return; }
            if (saved) { put(saved); return; }
            try { BabPass.postMessage(JSON.stringify({ t: 'creds' })); } catch (e) {}
          }
          function offer() {
            var fields = passwordFields();
            if (!fields.length) { return; }
            var pass = fields[0];
            if (!pass.value) { return; }
            var form = pass.form || document;
            var user = userField(form);
            try {
              BabPass.postMessage(JSON.stringify({ t: 'offer', user: user ? user.value : '', password: pass.value }));
            } catch (e) {}
          }
          document.addEventListener('submit', function () { setTimeout(offer, 60); }, true);
          document.addEventListener('click', function (event) {
            var target = event.target;
            if (!target) { return; }
            var label = (target.textContent || '') + ' ' + (target.value || '');
            if (/log ?in|sign ?in|دخول|تسجيل/i.test(label)) { setTimeout(offer, 400); }
          }, true);
          fill();
          document.addEventListener('DOMContentLoaded', fill);
          setTimeout(fill, 900);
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

    /** Puts the page back exactly as the site drew it, for night mode off. */
    val UNDARK_JS: String = """
        (function () {
          if (!window.__babDark) { return; }
          window.__babDark = false;
          try { if (window.__babDarkObserver) { window.__babDarkObserver.disconnect(); } } catch (e) {}
          window.__babDarkObserver = null;
          var all;
          try { all = document.querySelectorAll('*'); } catch (e) { return; }
          for (var i = 0; i < all.length; i++) {
            var el = all[i];
            if (el.__babStyle !== undefined) {
              if (el.__babStyle === null) { el.removeAttribute('style'); }
              else { el.setAttribute('style', el.__babStyle); }
              el.__babStyle = undefined;
            }
          }
          try {
            document.documentElement.style.removeProperty('background-color');
            document.documentElement.style.removeProperty('color-scheme');
            if (document.body) {
              document.body.style.removeProperty('background-color');
              document.body.style.removeProperty('color');
            }
          } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Dark pages, done on the page itself so the result is the same on every
     * phone. Each element is read as it is drawn: a light surface becomes a dark
     * one of the same hue, dark text becomes light text, and anything that is a
     * picture or a video is left completely alone. Nothing is inverted with a
     * filter, so photos, logos and colours keep looking like themselves.
     */
    val DARK_JS: String = """
        (function () {
          if (window.__babDark) { return; }
          window.__babDark = true;

          var SKIP = {IMG:1, VIDEO:1, CANVAS:1, SVG:1, PICTURE:1, IFRAME:1, OBJECT:1, EMBED:1, MAP:1};

          function rgb(text) {
            var m = /rgba?\(\s*([0-9.]+)[,\s]+([0-9.]+)[,\s]+([0-9.]+)(?:[,\s\/]+([0-9.]+))?\s*\)/.exec(text || '');
            if (!m) { return null; }
            return { r: +m[1], g: +m[2], b: +m[3], a: m[4] === undefined ? 1 : +m[4] };
          }
          function lum(c) { return (0.2126 * c.r + 0.7152 * c.g + 0.0722 * c.b) / 255; }
          function hsl(c) {
            var r = c.r / 255, g = c.g / 255, b = c.b / 255;
            var max = Math.max(r, g, b), min = Math.min(r, g, b);
            var l = (max + min) / 2, h = 0, s = 0;
            if (max !== min) {
              var d = max - min;
              s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
              if (max === r) { h = (g - b) / d + (g < b ? 6 : 0); }
              else if (max === g) { h = (b - r) / d + 2; }
              else { h = (r - g) / d + 4; }
              h = h / 6;
            }
            return { h: h * 360, s: s * 100, l: l * 100 };
          }
          function css(h, s, l) { return 'hsl(' + Math.round(h) + ',' + Math.round(s) + '%,' + Math.round(l) + '%)'; }
          function surface(c) {
            var v = hsl(c);
            return css(v.h, Math.min(v.s, 40), 8 + (100 - v.l) * 0.13);
          }
          function ink(c) {
            var v = hsl(c);
            return css(v.h, Math.min(v.s, 25), Math.min(96, 74 + (50 - v.l) * 0.4));
          }

          function remember(el) {
            if (el.__babStyle === undefined) { el.__babStyle = el.getAttribute('style'); }
          }

          function paint(el) {
            if (!el || el.nodeType !== 1) { return; }
            if (SKIP[el.tagName]) { return; }
            var cs;
            try { cs = getComputedStyle(el); } catch (e) { return; }
            if (!cs) { return; }
            var bg = rgb(cs.backgroundColor);
            var fg = rgb(cs.color);
            if (bg && bg.a > 0.6 && lum(bg) > 0.5) {
              remember(el);
              el.style.setProperty('background-color', surface(bg), 'important');
            }
            if (fg && fg.a > 0.5 && lum(fg) < 0.5) {
              remember(el);
              el.style.setProperty('color', ink(fg), 'important');
            }
          }

          function run() {
            var nodes;
            try { nodes = document.querySelectorAll('body, body *'); } catch (e) { return; }
            var limit = Math.min(nodes.length, 6000);
            for (var i = 0; i < limit; i++) {
              try { paint(nodes[i]); } catch (e) {}
            }
            try {
              document.documentElement.style.setProperty('background-color', '#101014', 'important');
              document.documentElement.style.setProperty('color-scheme', 'dark', 'important');
              if (document.body) {
                document.body.style.setProperty('background-color', '#121216', 'important');
                document.body.style.setProperty('color', '#e6e2ea', 'important');
              }
            } catch (e) {}
          }

          var pending = null;
          function later() {
            if (pending) { return; }
            pending = setTimeout(function () { pending = null; try { run(); } catch (e) {} }, 400);
          }
          try {
            window.__babDarkObserver = new MutationObserver(later);
            window.__babDarkObserver.observe(document.documentElement, { childList: true, subtree: true });
          } catch (e) {}
          run();
          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', run);
          }
        })();
    """.trimIndent()

    /**
     * Makes a page lay itself out as it would on a laptop. Some sites read the
     * user agent, some also read the viewport width, so the meta tag is
     * rewritten to a desktop width and kept that way.
     */
    val DESKTOP_JS: String = """
        (function () {
          var WIDTH = 'width=1280';
          // The width is the desktop mode. Almost every page declares its own
          // phone width (width=device-width), and a page left with that lays
          // itself out as a phone whatever the name says: the mode reloaded the
          // page and it came back exactly as before. So the page's own viewport
          // is answered with the desktop width as the parser meets it, before
          // the first layout, and only while the document is still loading.
          function isViewport(node) {
            return node && node.nodeType === 1 && node.tagName === 'META' &&
              String(node.getAttribute('name') || '').toLowerCase() === 'viewport';
          }
          function claim(meta) {
            try { if (meta.getAttribute('content') !== WIDTH) { meta.setAttribute('content', WIDTH); } } catch (e) {}
          }
          function claimAll() {
            var found = false;
            try {
              var metas = document.getElementsByTagName('meta');
              for (var i = 0; i < metas.length; i++) {
                if (isViewport(metas[i])) { claim(metas[i]); found = true; }
              }
            } catch (e) {}
            return found;
          }
          function put() {
            try {
              if (claimAll()) { return true; }
              var root = document.head || document.documentElement;
              if (!root) { return false; }
              var meta = document.createElement('meta');
              meta.id = '__babDesktop';
              meta.setAttribute('name', 'viewport');
              meta.setAttribute('content', WIDTH);
              root.appendChild(meta);
              return true;
            } catch (e) { return false; }
          }
          put();
          try {
            var watch = new MutationObserver(function (records) {
              for (var r = 0; r < records.length; r++) {
                var rec = records[r];
                if (rec.type === 'attributes') { if (isViewport(rec.target)) { claim(rec.target); } continue; }
                for (var n = 0; n < rec.addedNodes.length; n++) {
                  var node = rec.addedNodes[n];
                  if (isViewport(node)) { claim(node); }
                }
              }
              if (!document.getElementById('__babDesktop')) { put(); }
            });
            watch.observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['content', 'name'] });
            var done = function () { put(); watch.disconnect(); };
            if (document.readyState === 'loading') {
              document.addEventListener('DOMContentLoaded', done);
            } else {
              done();
            }
          } catch (e) {}
        })();
    """.trimIndent()

    /** Wraps the extracted article in something readable. */
    fun readerPage(title: String, bodyHtml: String, size: Int, look: ReaderLook.Colours = ReaderLook.DARK_COLOURS): String {
        val safeTitle = title.replace("<", "&lt;")
        val c = look
        return """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              :root { color-scheme: ${c.scheme}; }
              html { background: ${c.background}; }
              body { margin: 0; padding: 18px 20px 60px; background: ${c.background}; color: ${c.text};
                     font-family: ${c.bodyFont}; font-size: ${size}px; line-height: 1.62; ${c.extra} }
              h1 { font-family: ${ReaderLook.SERIF}; font-size: ${size + 9}px; line-height: 1.25; margin: 0 0 18px; }
              h2, h3 { font-family: ${ReaderLook.SERIF}; line-height: 1.35; margin: 26px 0 10px; }
              p { margin: 0 0 16px; }
              a { color: ${c.link}; }
              img, video { max-width: 100%; height: auto; border-radius: 10px; }
              figure { margin: 20px 0; }
              figcaption { font-size: ${size - 3}px; color: ${c.muted}; }
              pre, code { background: ${c.code}; border-radius: 8px; padding: 2px 6px; font-size: ${size - 2}px; }
              blockquote { border-left: 3px solid ${c.link}; margin: 16px 0; padding: 2px 14px; color: ${c.muted}; }
              table { max-width: 100%; }
            </style>
            </head><body>
            <h1>$safeTitle</h1>
            $bodyHtml
            </body></html>
        """.trimIndent()
    }
}
