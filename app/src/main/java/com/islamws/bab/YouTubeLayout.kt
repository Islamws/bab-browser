package com.islamws.bab

/**
 * YouTube's watch page the way he asked for it: no comments at all, and the
 * videos that follow the one playing laid out as a grid across the full width,
 * the way the home page shows them, instead of a narrow column down one side
 * with a hole where the comments were.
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
          grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)) !important;
          gap: 18px 14px !important;
          align-items: start !important;
        }
        .__babYtGrid > * {
          width: auto !important;
          min-width: 0 !important;
          max-width: none !important;
          margin: 0 !important;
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

          function mark() {
            try {
              putStyle();
              if (document.querySelector('.' + MARK)) { return; }
              if (!/^\/watch/.test(location.pathname)) { return; }
              var list = findList();
              if (list) { list.classList.add(MARK); }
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
