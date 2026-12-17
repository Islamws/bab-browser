package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaProbeTest {

    @Test
    fun aPlayingPageIsRead() {
        val raw = "\"{\\\"playing\\\":true,\\\"muted\\\":false,\\\"position\\\":12000,\\\"duration\\\":60000," +
            "\\\"title\\\":\\\"Episode 93\\\",\\\"artwork\\\":\\\"https://cdn/a.jpg\\\",\\\"host\\\":\\\"shoof.vip\\\"}\""
        val state = MediaProbe.parse(raw)!!
        assertTrue(state.playing)
        assertEquals(12_000, state.position)
        assertEquals(60_000, state.duration)
        assertEquals("Episode 93", state.title)
        assertEquals("https://cdn/a.jpg", state.artwork)
        assertEquals("shoof.vip", state.host)
    }

    @Test
    fun aQuietPageIsReadAsQuiet() {
        val state = MediaProbe.parse("\"{\\\"playing\\\":false}\"")!!
        assertFalse(state.playing)
        assertEquals(0, state.position)
    }

    @Test
    fun nonsenseIsNothingPlaying() {
        assertNull(MediaProbe.parse(null))
        assertNull(MediaProbe.parse(""))
        assertNull(MediaProbe.parse("\"null\""))
        assertNull(MediaProbe.parse("undefined"))
    }

    @Test
    fun aMutedVideoIsNotSound() {
        val state = MediaProbe.parse("{\"playing\":true,\"muted\":true}")!!
        assertTrue(state.muted)
    }

    @Test
    fun seekCommandsCarryTheRightAmount() {
        assertTrue(MediaProbe.seekBy(-10_000).contains("-10000/1000"))
        assertTrue(MediaProbe.seekBy(30_000).contains("30000/1000"))
    }
}
