package com.islamws.bab

/**
 * YouTube's watch page the way he asked for it: no comments at all, the videos
 * that follow the one playing laid out as a grid across the full width, the
 * way the home page shows them, instead of a narrow column down one side with
 * a hole where the comments were, and the player staying with him at the top
 * of the page while he reads down through them.
 *
 * The two halves are deliberately different. Hiding the comments is a plain
 * rule, because the comments are one named part of the page. The grid cannot be
 * a plain rule: YouTube's desktop watch page puts the videos in a column that
 * is a flex item of a two-column row, and the list itself sits two elements
 * deeper than the part it is named after. So a small script finds the list by
 * what it holds - a run of children that each lead to a video - and marks it,
 * and the stylesheet only lays out what has been marked.
 *
 * Everything is keyed off that mark, so if YouTube changes its page and the
 * list cannot be found, nothing is marked and nothing is restyled: the page is
 * YouTube's own, not half of ours. The rules use logical sides only, so a
 * right-to-left page mirrors them by itself, and nothing here touches the
 * player, the home page or search.
 */
object YouTubeLayout {

    /** The pages it is added to: the same ones the shield knows YouTube by. */
    val ORIGINS: Set<String> = YouTubeAds.ORIGINS

    /** The host the setting knows YouTube by. */
    const val HOST = YouTubeAds.HOST

    /** The mark the script puts on the list, and the only thing the grid rules use. */
    const val MARK = "__babYtGrid"

    /** The mark the script puts on the page while the player is following him down. */
    const val PIN = "__babYtPinned"

    /**
     * What is hidden: the comments and the doorway to them, on the watch page
     * only, in both the desktop and the phone layout.
     */
    val HIDE: List<String> = listOf(
        "ytd-watch-flexy ytd-comments",
        "ytd-watch-flexy ytd-comments-header-renderer",
        "ytd-watch-flexy ytd-comment-thread-renderer",
        "ytd-watch-flexy #comments",
        "ytm-watch ytm-comments",
        "ytm-watch ytm-comments-entry-point-header-renderer",
        "ytm-watch ytm-comment-thread-renderer"
    )

    /**
     * The layout, and only ever on a page where the list was actually found:
     * the two columns become one, the player keeps the width, the videos come
     * under it, and the list itself becomes the grid.
     */
    val GRID: String = """
        ytd-watch-flexy:has(.__babYtGrid) #columns {
          display: block !important;
        }
        ytd-watch-flexy:has(.__babYtGrid) #primary {
          width: 100% !important;
          max-width: none !important;
          padding-inline: 0 !important;
        }
        ytd-watch-flexy:has(.__babYtGrid) #secondary {
          width: 100% !important;
          max-width: none !important;
          padding-inline: 0 !important;
          margin-block-start: 20px !important;
        }
        ytd-watch-flexy:has(.__babYtGrid) #secondary #items,
        ytd-watch-flexy:has(.__babYtGrid) #secondary #contents {
          width: 100% !important;
          max-width: none !important;
        }
        .__babYtGrid {
          display: grid !important;
          grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)) !important;
          gap: 22px 18px !important;
          align-items: start !important;
        }
        /* Four across wherever there is room for four readable cards, which is
           the width he watches at. Narrower than that the columns fall back to
           the automatic count above, so a phone still gets one or two. */
        @media (min-width: 900px) { .__babYtGrid { grid-template-columns: repeat(4, minmax(0, 1fr)) !important; } }
        /* The card itself, stacked instead of side by side: YouTube lays a
           list row out with the picture beside the words, which leaves the
           title a narrow strip. The picture takes the card's width and the
           words go under it, the way the home page shows them. */
        .__babYtGrid [class*="ytLockupViewModelHost"] {
          flex-direction: column !important;
          align-items: stretch !important;
        }
        .__babYtGrid [class*="ytLockupViewModelContentImage"] {
          width: 100% !important;
          min-width: 0 !important;
        }
        .__babYtGrid yt-thumbnail-view-model,
        .__babYtGrid [class*="ytThumbnailViewModelImage"] {
          width: 100% !important;
          min-width: 0 !important;
        }
        .__babYtGrid [class*="ytLockupViewModelMetadata"] {
          width: 100% !important;
          min-width: 0 !important;
          margin-inline-start: 0 !important;
          margin-block-start: 8px !important;
        }
        /* The title, given room to be read: a size of its own and two lines
           before it is cut, whatever YouTube is using for it this week. */
        .__babYtGrid h3,
        .__babYtGrid [class*="lockup-metadata"][class*="title"],
        .__babYtGrid yt-lockup-metadata-view-model h3 {
          font-size: 15px !important;
          line-height: 1.4 !important;
          white-space: normal !important;
          -webkit-line-clamp: 2 !important;
        }
        .__babYtGrid > * {
          width: auto !important;
          min-width: 0 !important;
          max-width: none !important;
          margin: 0 !important;
        }
        /* While he reads the videos, the one playing stays with him. This is
           sticky, inside the page's own scrolling: the browser holds it there
           itself, so there is no scroll event to miss and nothing for YouTube
           to undo on its next frame.

           Sticky is only as tall as the box it lives in, so the two column
           wrappers are turned into plain contents boxes and the player becomes
           a child of the column that spans the whole page - that is what gives
           it the whole grid to stay stuck over. The overflow that would crop a
           stuck element is opened up in the same breath, and the player is
           lifted over the videos so they pass under it. Logical sides only, so
           an Arabic page mirrors it. */
        ytd-watch-flexy:has(.__babYtGrid) #columns,
        ytd-watch-flexy:has(.__babYtGrid) #primary,
        ytd-watch-flexy:has(.__babYtGrid) #primary-inner {
          overflow: visible !important;
        }
        ytd-watch-flexy:has(.__babYtGrid) #primary,
        ytd-watch-flexy:has(.__babYtGrid) #primary-inner {
          display: contents !important;
        }
        ytd-watch-flexy:has(.__babYtGrid) ytd-player,
        ytd-watch-flexy:has(.__babYtGrid) #player,
        ytd-watch-flexy:has(.__babYtGrid) #player-container-outer {
          position: sticky !important;
          inset-block-start: 56px !important;
          z-index: 2001 !important;
        }
        /* The one-column page - what YouTube serves when the window is not
           wide enough for two - already puts the videos under the player, so
           there is no list to mark and the rules above never start. There the
           player sits in its own full-width box straight inside the watch
           page, which runs the whole height of the page, so that box alone is
           made sticky under the top bar and the videos pass under it. */
        /* Theater mode does the same on the two-column page: the player
           leaves the column for that full-width box, so the column's rules
           above hold an empty place and the player itself scrolls away. Not in
           full screen, where the box is the whole screen. */
        ytd-watch-flexy:not([is-two-columns_]):not([fullscreen]) #full-bleed-container,
        ytd-watch-flexy[theater]:not([fullscreen]) #full-bleed-container {
          position: sticky !important;
          inset-block-start: var(--ytd-masthead-height, 56px) !important;
          z-index: 2001 !important;
        }
    """.trimIndent()

    /** Whether the sheet belongs on this site at all. */
    fun shouldApply(host: String, enabled: Boolean): Boolean {
        if (!enabled) return false
        val clean = host.lowercase().removePrefix("www.").trim()
        if (clean.isEmpty()) return false
        return clean == HOST || clean.endsWith("." + HOST)
    }

    /** The whole stylesheet, comments first and the layout after it. */
    fun css(): String = HIDE.joinToString(",") + "{display:none!important}\n" + GRID

    private fun jsString(text: String): String =
        "'" + text.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n") + "'"

    val SCRIPT: String = """
        (function () {
          if (window.__babYtLayout) { return; }
          window.__babYtLayout = 1;
          var MARK = '$MARK';
          var PIN = '$PIN';
          var css = ${jsString(css())};

          function putStyle() {
            if (document.getElementById('__babYtLayout')) { return true; }
            var root = document.head || document.documentElement;
            if (!root) { return false; }
            var s = document.createElement('style');
            s.id = '__babYtLayout';
            s.textContent = css;
            root.appendChild(s);
            return true;
          }

          // The list: the deepest box inside the column beside the player whose
          // children are several videos in a row. Found by what it holds, not by
          // what YouTube calls it, because the names move.
          function findList() {
            // The side column on the two-column page. On the one-column page -
            // what YouTube serves when the window is a little too narrow -
            // the same videos are moved under the video instead, into the
            // related box there, and the side column is left empty.
            var side = document.querySelector('ytd-watch-flexy #secondary');
            if (side && !side.querySelector('a[href*="/watch?v="]')) { side = null; }
            var root = side || document.querySelector('ytd-watch-flexy #related') ||
                       document.querySelector('ytm-watch');
            if (!root) { return null; }
            var best = null;
            var boxes = root.querySelectorAll('div, ul, ytd-item-section-renderer, ytm-item-section-renderer');
            for (var i = 0; i < boxes.length; i++) {
              var el = boxes[i];
              var kids = 0;
              for (var j = 0; j < el.children.length; j++) {
                var child = el.children[j];
                if (child.querySelector && child.querySelector('a[href*="/watch?v="]')) { kids++; }
              }
              if (kids < 3) { continue; }
              if (!best || kids > best.kids || (kids === best.kids && best.el.contains(el))) {
                best = { el: el, kids: kids };
              }
            }
            return best ? best.el : null;
          }

          // The player stays with him while he reads the videos: when its top
          // edge has gone above the page, it is shifted back down by that much
          // and drawn smaller, and let go again when he scrolls up. It is only
          // ever done on a page where the list was found, and it moves the
          // player with a transform rather than taking it out of the page, so
          // YouTube keeps sizing its own video and nothing on the page jumps.
          //
          // Nothing here is looked up by the name YouTube gave it this week.
          // The player is found from the video, the bar from what is actually
          // fixed at the top of the page, and the scroll is read from the page
          // itself, so the same code holds on the wide page here and on the
          // phone layout he watches.
          var BOX = '__babYtPlayerBox';
          var bar = null;
          var applied = 0;

          // The player's own box. Not by a name: YouTube's player wrappers are
          // named differently from page to page, and a name that is missing is
          // a pin that silently never happens. So the box is the thing in the
          // column that holds the video - found from the video, through a
          // shadow root if that is where YouTube put it - and, if no video can
          // be reached at all, the tallest thing at the top of the column.
          function playerBox() {
            var root = document.querySelector('ytd-watch-flexy');
            if (!root) { return null; }
            var col = root.querySelector('#primary-inner') || root.querySelector('#primary') || root;
            function inColumn(el) {
              while (el && el.parentElement && el.parentElement !== col) { el = el.parentElement; }
              return el && el.parentElement === col ? el : null;
            }
            var video = root.querySelector('video.html5-main-video') || root.querySelector('video');
            if (video) {
              var host = video.closest('ytd-player') || video.closest('#player') || video.closest('[id*="player"]');
              // The player itself is the box: the closest thing that holds the
              // video and the controls, not a wrapper that may carry a banner.
              if (host && (host === col || col.contains(host))) { return host; }
              if (host) { var b = inColumn(host); if (b) { return b; } }
              // Theater mode and the one-column page move the player out of
              // the column into a full-width box of its own: that box is the
              // player then, never the tallest thing left in the column (which
              // is the title and the buttons under it).
              var full = video.closest('#full-bleed-container');
              if (full) { return full; }
            }
            // The video may live inside a shadow root, where a page query cannot
            // see it: ask the player's hosts themselves.
            var hosts = root.querySelectorAll('ytd-player, ytd-player-container, #player, #player-container, .html5-video-player');
            for (var i = 0; i < hosts.length; i++) {
              var sr = hosts[i].shadowRoot;
              if (!sr) { continue; }
              if (sr.querySelector('video')) {
                var sh = hosts[i];
                if (col.contains(sh)) { return sh; }
                var sb = inColumn(sh); if (sb) { return sb; }
              }
            }
            var wide = root.querySelector('#full-bleed-container');
            if (wide && wide.getBoundingClientRect().height > 120) { return wide; }
            var best = null;
            for (var j = 0; j < col.children.length; j++) {
              var c = col.children[j];
              var h = c.getBoundingClientRect().height;
              if (h > 120 && (!best || h > best.h)) { best = { el: c, h: h }; }
            }
            return best ? best.el : null;
          }

          // The bar at the top of the page, whatever YouTube calls it: the
          // fixed thing that is actually sitting across the top right now.
          function barGap() {
            if (!bar || !document.contains(bar)) {
              bar = null;
              var names = ['#masthead-container', 'ytd-masthead', '#masthead', 'ytm-header-bar', 'header'];
              for (var i = 0; i < names.length; i++) {
                var c = document.querySelector(names[i]);
                if (!c) { continue; }
                var pos = getComputedStyle(c).position;
                if (pos === 'fixed' || pos === 'sticky') { bar = c; break; }
              }
            }
            if (!bar) { return 0; }
            var r = bar.getBoundingClientRect();
            if (r.bottom <= 0 || r.top > 2 || r.height > window.innerHeight * 0.4) { return 0; }
            return Math.max(0, Math.round(r.bottom));
          }

          function pin() {
            try {
              var host = document.querySelector('ytd-watch-flexy');
              if (!host) { return; }
              if (!document.querySelector('.' + MARK)) { letGo(); return; }
              var box = document.querySelector('.' + BOX) || playerBox();
              if (!box) { return; }
              if (!box.classList.contains(BOX)) { box.classList.add(BOX); }
              var gap = barGap();
              // Where the player would sit without us: the stylesheet is doing
              // the holding, so this is normally at or below the top and there
              // is nothing to do. It only goes above when the stylesheet could
              // not hold it on this page.
              var natural = box.getBoundingClientRect().top - applied;
              if (natural > -2) { letGo(); return; }
              var height = box.offsetHeight || box.getBoundingClientRect().height;
              if (!height) { letGo(); return; }
              var shift = gap - natural;
              // Never more than a third of the screen.
              var most = window.innerHeight * 0.3;
              var full = height > most && most > 0 ? Math.max(0.3, most / height) : 1;
              var ease = Math.min(1, Math.max(0, shift) / Math.max(1, height));
              var scale = 1 + (full - 1) * ease;
              applied = Math.round(shift);
              box.style.setProperty('transform', 'translateY(' + applied + 'px) scale(' + scale.toFixed(3) + ')', 'important');
              box.style.setProperty('transform-origin', 'top center', 'important');
              box.style.setProperty('position', 'relative', 'important');
              box.style.setProperty('z-index', '2001', 'important');
              host.classList.add(PIN);
            } catch (e) {}
          }

          function letGo() {
            try {
              var host = document.querySelector('ytd-watch-flexy');
              var box = document.querySelector('.' + BOX);
              var holding = applied !== 0 || (host && host.classList.contains(PIN));
              applied = 0;
              if (!holding) { return; }
              if (box) {
                box.style.removeProperty('transform');
                box.style.removeProperty('transform-origin');
                box.style.removeProperty('position');
                box.style.removeProperty('z-index');
              }
              if (host) { host.classList.remove(PIN); }
            } catch (e) {}
          }

          var frame = null;
          function onScroll() {
            if (frame) { return; }
            frame = requestAnimationFrame(function () { frame = null; pin(); });
          }
          // Capture, so a page that scrolls a box of its own is followed too,
          // and the document as well, for the same reason.
          window.addEventListener('scroll', onScroll, true);
          document.addEventListener('scroll', onScroll, true);
          window.addEventListener('resize', onScroll);
          window.addEventListener('orientationchange', onScroll);
          // And the finger itself, with a short watch after it, for a browser
          // that moves the page without ever delivering a scroll event.
          var watching = null;
          function touching() {
            pin();
            if (watching) { clearTimeout(watching); }
            watching = setTimeout(function () {
              var tick = setInterval(pin, 120);
              setTimeout(function () { clearInterval(tick); }, 1500);
            }, 250);
          }
          var moves = ['touchstart', 'touchmove', 'touchend', 'wheel', 'mousedown', 'keydown'];
          for (var mi = 0; mi < moves.length; mi++) {
            window.addEventListener(moves[mi], touching, { passive: true, capture: true });
          }
          // And a slow heartbeat, so a page that moves without telling anyone
          // still keeps the player with him. It reads one number and does
          // nothing unless the page actually moved.
          var lastTop = null;
          setInterval(function () {
            try {
              if (document.hidden) { return; }
              var host = document.querySelector('ytd-watch-flexy');
              if (!host || !document.querySelector('.' + MARK)) { return; }
              var box = document.querySelector('.' + BOX) || playerBox();
              if (!box) { return; }
              var where = Math.round(box.getBoundingClientRect().top - applied);
              if (lastTop !== null && Math.abs(where - lastTop) < 2) { return; }
              lastTop = where;
              pin();
            } catch (e) {}
          }, 400);

          function mark() {
            try {
              putStyle();
              pin();
              if (document.querySelector('.' + MARK)) { return; }
              if (!/^\/watch/.test(location.pathname)) { return; }
              var list = findList();
              if (list) { list.classList.add(MARK); }
              pin();
            } catch (e) {}
          }

          // YouTube rebuilds its page as it goes and on every navigation, so the
          // mark is put back, at most twice a second, and never in a loop.
          var pending = null;
          function later() {
            if (pending) { return; }
            pending = setTimeout(function () { pending = null; mark(); }, 500);
          }
          try {
            new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true });
          } catch (e) {}
          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', mark);
          }
          mark();
        })();
    """.trimIndent()
}
