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
        // Every layout rule is keyed off the mark, so an unmarked page is YouTube's own.
        val layoutRules = css.lines().filter { it.contains("{") && !it.contains("display:none") }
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
    fun thePlayerFollowsHimDownThePageOnlyAfterTheListIsFound() {
        val css = YouTubeLayout.css()
        // The shift itself comes from the script, and only means anything on a
        // page where the list was found.
        val pinned = css.lines().filter { it.contains(YouTubeLayout.PIN) }
        assertTrue(pinned.isNotEmpty())
        pinned.forEach { line -> assertTrue(line, line.contains(".__babYtGrid")) }
        assertTrue(css.contains("translateY(var(--babYtPin"))
        val script = YouTubeLayout.SCRIPT
        assertTrue(script.contains("addEventListener('scroll'"))
        assertTrue(script.contains("requestAnimationFrame"))
        assertTrue(script.contains(YouTubeLayout.PIN))
        assertTrue(script.contains("document.querySelector('.' + MARK)"))
        // It shifts the player; it never takes it out of the page.
        assertTrue(!css.contains("position: fixed"))
        // The player and the bar are found by what they are, not by the names
        // YouTube happens to use on one page.
        assertTrue(css.contains(".__babYtPlayerBox"))
        assertTrue(script.contains("querySelector('video"))
        assertTrue(script.contains("closest('ytd-player')"))
        assertTrue(script.contains("getComputedStyle(c).position"))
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
}
