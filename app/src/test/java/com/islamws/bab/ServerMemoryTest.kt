package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerMemoryTest {

    @Test
    fun aHostThatThrottledACrowdStartsGentlerNextTime() {
        val stored = ServerMemory.afterRefusal("", "Files.Example.com", 8)
        assertEquals(4, ServerMemory.capFor(stored, "files.example.com", 8))
        // A smaller ask is never raised by memory.
        assertEquals(2, ServerMemory.capFor(stored, "files.example.com", 2))
        // Other hosts are untouched.
        assertEquals(8, ServerMemory.capFor(stored, "other.example.com", 8))
    }

    @Test
    fun theCapOnlyEverFalls() {
        var stored = ServerMemory.afterRefusal("", "host.example", 8)
        stored = ServerMemory.afterRefusal(stored, "host.example", 4)
        assertEquals(2, ServerMemory.capFor(stored, "host.example", 8))
        stored = ServerMemory.afterRefusal(stored, "host.example", 16)
        assertEquals(2, ServerMemory.capFor(stored, "host.example", 8))
    }

    @Test
    fun oneConnectionRefusedTeachesNothing() {
        assertEquals("", ServerMemory.afterRefusal("", "host.example", 1))
        assertEquals(8, ServerMemory.capFor(null, "host.example", 8))
        assertEquals(8, ServerMemory.capFor("nonsense", "host.example", 8))
    }
}
