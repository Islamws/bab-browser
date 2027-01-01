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
        /* While he reads the videos, the one playing stays with him: once its
           top edge would leave the page it is shifted down by exactly that
           much, and drawn smaller so the titles underneath still have room.
           It is a shift, not a fixed position: the page keeps the room the
           player had, so nothing jumps and YouTube keeps sizing its own video.
           The two numbers come from the script; without them this does
           nothing. */
        ytd-watch-flexy:has(.__babYtGrid).__babYtPinned #player-container-outer {
          position: relative !important;
          z-index: 2001 !important;
          transform-origin: top center !important;
          transform: translateY(var(--babYtPin, 0px)) scale(var(--babYtPinScale, 1)) !important;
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
            var root = document.querySelector('ytd-watch-flexy #secondary') ||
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
          function pin() {
            try {
              var host = document.querySelector('ytd-watch-flexy');
              if (!host || !document.querySelector('.' + MARK)) { return; }
              var box = document.querySelector('#player');
              var skin = document.querySelector('#player-container-outer');
              if (!box || !skin) { return; }
              // The bar at the top of YouTube's page is fixed, so the player
              // stops just under it, and follows it down if it slides away.
              var head = document.querySelector('#masthead-container');
              var gap = head ? Math.max(0, Math.round(head.getBoundingClientRect().bottom)) : 0;
              var shift = gap - box.getBoundingClientRect().top;
              var height = box.getBoundingClientRect().height;
              if (!height) { height = skin.getBoundingClientRect().height; }
              // Never more than a third of the screen: the whole player if it
              // already fits, and otherwise shrunk into place as he scrolls,
              // so the titles underneath keep their room.
              var most = window.innerHeight * 0.3;
              var full = height > most && most > 0 ? Math.max(0.3, most / height) : 1;
              var ease = Math.min(1, Math.max(0, shift) / Math.max(1, height));
              var scale = 1 + (full - 1) * ease;
              if (shift > 1) {
                host.style.setProperty('--babYtPin', Math.round(shift) + 'px');
                host.style.setProperty('--babYtPinScale', scale.toFixed(3));
                host.classList.add(PIN);
              } else {
                host.classList.remove(PIN);
              }
            } catch (e) {}
          }

          var frame = null;
          function onScroll() {
            if (frame) { return; }
            frame = requestAnimationFrame(function () { frame = null; pin(); });
          }
          // Capture, because the phone layout scrolls a box of its own rather
          // than the page.
          window.addEventListener('scroll', onScroll, true);
          window.addEventListener('resize', onScroll);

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
