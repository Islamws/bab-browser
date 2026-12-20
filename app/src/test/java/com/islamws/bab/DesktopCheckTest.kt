package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopCheckTest {

    @Test
    fun aDesktopPageSaysSo() {
        assertEquals(
            "laid out 1280 wide (desktop) · desktop name · width at start",
            DesktopCheck.describe("1280|pc", early = true, sentDesktop = true)
        )
    }

    @Test
    fun aPhoneWidthPageSaysWhatWentWrong() {
        assertEquals(
            "laid out 393 wide (phone) · desktop name · width added after load",
            DesktopCheck.describe("393|pc", early = false, sentDesktop = true)
        )
        assertEquals(
            "laid out 393 wide (phone) · phone name sent · width at start",
            DesktopCheck.describe("393|phone", early = true, sentDesktop = false)
        )
    }

    @Test
    fun noAnswerIsNotACrash() {
        assertEquals(
            "width unknown · desktop name · width at start",
            DesktopCheck.describe(null, early = true, sentDesktop = true)
        )
    }
}
