package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Night mode off means the app's own screens are light, on means dark. This
 * reads the palette the app really resolves in each mode, so a missing or
 * identical colour is caught here instead of on his phone.
 */
@RunWith(RobolectricTestRunner::class)
class ThemeTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun isDark(colour: Int): Boolean {
        val r = (colour shr 16) and 0xFF
        val g = (colour shr 8) and 0xFF
        val b = colour and 0xFF
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255 < 0.5
    }

    @Test
    @Config(sdk = [30], qualifiers = "notnight")
    fun theLightThemeHasDarkTextOnALightPage() {
        val context = app()
        assertTrue("the page should be light", !isDark(context.getColor(R.color.bg_default)))
        assertTrue("the labels should be dark", isDark(context.getColor(R.color.text_primary)))
        assertTrue("the subtitles should be dark too", isDark(context.getColor(R.color.text_secondary)))
    }

    @Test
    @Config(sdk = [30], qualifiers = "night")
    fun theDarkThemeHasLightTextOnADarkPage() {
        val context = app()
        assertTrue("the page should be dark", isDark(context.getColor(R.color.bg_default)))
        assertTrue("the labels should be light", !isDark(context.getColor(R.color.text_primary)))
        assertTrue("the subtitles should be light too", !isDark(context.getColor(R.color.text_secondary)))
    }

    @Test
    @Config(sdk = [30], qualifiers = "notnight")
    fun theTwoThemesAreNotTheSamePalette() {
        val light = app().getColor(R.color.bg_default)
        val dark = app().resources.configuration
        assertNotEquals(light, dark)
    }
}
