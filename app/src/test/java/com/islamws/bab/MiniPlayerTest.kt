package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerTest {

    @Test
    fun thePagesAnswerGivesTheVideosBox() {
        val box = MiniPlayer.parse("\"0,56.5,412,231.75,412,0\"")!!
        assertEquals(56.5f, box.top, 0.001f)
        assertEquals(231.75f, box.height, 0.001f)
        assertEquals(412f, box.pageWidth, 0.001f)
        assertTrue(!box.paused)
        assertTrue(MiniPlayer.parse("10,20,300,170,400,1")!!.paused)
    }

    @Test
    fun noVideoMeansNoWindow() {
        assertNull(MiniPlayer.parse("\"\""))
        assertNull(MiniPlayer.parse(null))
        assertNull(MiniPlayer.parse("null"))
        assertNull(MiniPlayer.parse("0,0,0,0,412,0"))
    }
}
