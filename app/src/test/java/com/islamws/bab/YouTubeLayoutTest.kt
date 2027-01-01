package com.islamws.bab

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sheet is for YouTube's watch page and nothing else, it hides the
 * comments, and it turns the videos after the player into a grid.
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
        assertTrue(css.contains("ytd-watch-flexy ytd-comments"))
        assertTrue(css.contains("ytm-watch ytm-comments"))
        assertTrue(css.contains("{display:none!important}"))
        // Scoped: every hiding rule names the watch page first.
        val hideRule = css.substringBefore("{display:none")
        hideRule.split(",").forEach { selector ->
            assertTrue(selector, selector.startsWith("ytd-watch-flexy ") || selector.startsWith("ytm-watch "))
        }
    }

    @Test
    fun theVideosAfterThePlayerBecomeAGrid() {
        val css = YouTubeLayout.css()
        assertTrue(css.contains("display: grid !important"))
        assertTrue(css.contains("grid-template-columns: repeat(auto-fill"))
        assertTrue(css.contains("section-identifier=\"related-items\""))
    }

    @Test
    fun theScriptCarriesTheSheetAndCanPutItBack() {
        assertTrue(YouTubeLayout.SCRIPT.contains("__babYtLayout"))
        assertTrue(YouTubeLayout.SCRIPT.contains("display:none!important"))
        assertTrue(YouTubeLayout.SCRIPT.contains("MutationObserver"))
        // The sheet is written into the script as one literal, quotes escaped.
        assertTrue(!YouTubeLayout.SCRIPT.contains("' +"))
    }
}
