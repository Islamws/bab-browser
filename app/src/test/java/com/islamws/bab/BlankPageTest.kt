package com.islamws.bab

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The card is only worth showing when the page is empty by every measure, so
 * every one of these has to hold.
 */
class BlankPageTest {

    @Test
    fun aShellWithNoWordsIsBlank() {
        assertTrue(BlankPage.looksBlank(9, 0, 0, 900))
    }

    @Test
    fun aPageWithWordsIsNotBlank() {
        assertTrue(!BlankPage.looksBlank(9, 120, 0, 900))
    }

    @Test
    fun aPageWithSomethingToLookAtOrPressIsNotBlank() {
        assertTrue(!BlankPage.looksBlank(9, 0, 1, 900))
    }

    @Test
    fun aPageWithoutScriptsIsNotBlank() {
        assertTrue(!BlankPage.looksBlank(BlankPage.MIN_SCRIPTS - 1, 0, 0, 900))
    }

    @Test
    fun aPageWithNoElementsIsNotBlank() {
        assertTrue(!BlankPage.looksBlank(9, 0, 0, 0))
    }

    @Test
    fun theBoundariesAreOnTheQuietSide() {
        assertTrue(!BlankPage.looksBlank(BlankPage.MIN_SCRIPTS, BlankPage.MAX_TEXT, 0, 1))
        assertTrue(BlankPage.looksBlank(BlankPage.MIN_SCRIPTS, BlankPage.MAX_TEXT - 1, 0, 1))
    }
}
