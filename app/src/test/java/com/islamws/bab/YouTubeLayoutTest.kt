package com.islamws.bab

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sheet is for YouTube's watch page and nothing else, it hides the
 * comments, and it only lays the videos out once the script has found the list.
 */
class YouTubeLayoutTest {

    @Test
    fun itBelongsToYouTubesOwnSites() {
        assertTrue(YouTubeLayout.shouldApply("youtube.com", true))
        assertTrue(YouTubeLayout.shouldApply("www.youtube.com", true))
        assertTrue(YouTubeLayout.shouldApply("m.youtube.com", true))
        assertTrue(YouTubeLayout.shouldApply("music.youtube.com", true))
    }

    @Test
    fun itStaysOffEverywhereElseAndWhenSwitchedOff() {
        assertTrue(!YouTubeLayout.shouldApply("notyoutube.com", true))
        assertTrue(!YouTubeLayout.shouldApply("youtube.com.evil.example", true))
        assertTrue(!YouTubeLayout.shouldApply("google.com", true))
        assertTrue(!YouTubeLayout.shouldApply("", true))
        assertTrue(!YouTubeLayout.shouldApply("youtube.com", false))
    }

    @Test
    fun theCommentsAreHiddenOnTheWatchPageOnly() {
        val css = YouTubeLayout.css()
        val hideRule = css.substringBefore("{display:none")
        hideRule.split(",").forEach { selector ->
            assertTrue(selector, selector.startsWith("ytd-watch-flexy ") || selector.startsWith("ytm-watch "))
        }
        assertTrue(css.contains("ytd-watch-flexy ytd-comments"))
        assertTrue(css.contains("ytm-watch ytm-comments"))
    }

    @Test
    fun theLayoutWaitsForTheListToBeFound() {
        val css = YouTubeLayout.css()
        // Every layout rule is keyed off the mark, so an unmarked page is YouTube's own -
        // all but the one that keeps the player at the top of the one-column page,
        // which has no list to mark and only makes the player's own box sticky.
        val layoutRules = css.lines().filter {
            it.contains("{") && !it.contains("display:none") && !it.contains("#full-bleed-container")
        }
        assertTrue(layoutRules.isNotEmpty())
        layoutRules.forEach { line ->
            assertTrue(line, line.contains(".__babYtGrid") || line.trim().startsWith(".__babYtGrid"))
        }
        assertTrue(css.contains("display: grid !important"))
        assertTrue(css.contains("grid-template-columns: repeat(auto-fill"))
        assertTrue(css.contains("display: block !important"))
        // Logical sides only, so a right-to-left page mirrors the layout itself.
        assertTrue(!css.contains("margin-left"))
        assertTrue(!css.contains("padding-left"))
        assertTrue(!css.contains("margin-right"))
        assertTrue(!css.contains("padding-right"))
    }

    @Test
    fun thePlayerIsHeldByThePageItself() {
        val css = YouTubeLayout.css()
        // The holding is the stylesheet's job: sticky, inside the page's own
        // scroll, so no scroll event can be missed and YouTube cannot undo it.
        assertTrue(css.contains("position: sticky !important"))
        assertTrue(css.contains("inset-block-start: 56px !important"))
        // Sticky is only as tall as its box, so the column wrappers become
        // contents boxes and the player gets the whole page to stay stuck over.
        assertTrue(css.contains("display: contents !important"))
        assertTrue(css.contains("overflow: visible !important"))
        assertTrue(!css.contains("position: fixed"))
        // And it is still only ever on a page where the list was found.
        css.lines().filter { it.contains("sticky") || it.contains("contents") }
            .forEach { line -> assertTrue(line, !line.contains("{") || line.contains(".__babYtGrid")) }
        val script = YouTubeLayout.SCRIPT
        // The script only steps in when the stylesheet could not hold it: it
        // takes over after the player has actually gone above the top, and
        // gives the player back the moment the stylesheet holds it again.
        assertTrue(script.contains("natural > -2"))
        assertTrue(script.contains("removeProperty('transform')"))
        assertTrue(script.contains(YouTubeLayout.MARK))
        assertTrue(script.contains("querySelector('video"))
    }

    @Test
    fun theScriptFindsTheListByWhatItHolds() {
        val script = YouTubeLayout.SCRIPT
        assertTrue(script.contains("a[href*=\"/watch?v=\"]"))
        assertTrue(script.contains("classList.add"))
        assertTrue(script.contains(YouTubeLayout.MARK))
        assertTrue(script.contains("ytd-watch-flexy #secondary"))
        assertTrue(script.contains("MutationObserver"))
        // It never touches the player or the page around it.
        assertTrue(!script.contains("#movie_player"))
        assertTrue(!script.contains("innerHTML"))
    }

    @Test
    fun theOneColumnPageKeepsThePlayerAtTheTopToo() {
        val css = YouTubeLayout.css()
        val rule = css.substringAfter("ytd-watch-flexy[theater]:not([fullscreen]) #full-bleed-container {")
            .substringBefore("}")
        assertTrue(rule.contains("position: sticky"))
        assertTrue(rule.contains("inset-block-start"))
        // Only the one-column page: the two-column one has its own rules.
        assertTrue(css.contains(":not([is-two-columns_])"))
    }

    @Test
    fun theaterModeKeepsThePlayerAtTheTop() {
        val css = YouTubeLayout.css()
        assertTrue(css.contains("ytd-watch-flexy[theater]:not([fullscreen]) #full-bleed-container"))
        // The script takes the full-width box as the player, not the title under it.
        assertTrue(YouTubeLayout.SCRIPT.contains("video.closest('#full-bleed-container')"))
    }

    @Test
    fun theOneColumnPageGetsTheGridToo() {
        val script = YouTubeLayout.SCRIPT
        // There the videos live under the video, in the related box, and the side column is empty.
        assertTrue(script.contains("ytd-watch-flexy #related"))
        assertTrue(script.contains("!side.querySelector('a[href*=\"/watch?v=\"]')"))
    }
}
