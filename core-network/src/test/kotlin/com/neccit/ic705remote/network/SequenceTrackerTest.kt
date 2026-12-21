package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.protocol.InboundSequenceChecker
import com.neccit.ic705remote.network.protocol.SequenceTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SequenceTrackerTest {

    @Test
    fun `tracker increments sequence`() {
        val tracker = SequenceTracker()
        assertEquals(0, tracker.next())
        assertEquals(1, tracker.next())
        assertEquals(2, tracker.next())
    }

    @Test
    fun `tracker wraps at 0xFFFF`() {
        val tracker = SequenceTracker()
        repeat(0xFFFF) { tracker.next() }
        assertEquals(0xFFFF, tracker.next())
        assertEquals(0, tracker.next())
    }

    @Test
    fun `inbound checker detects no gaps on consecutive`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        checker.onReceive(1)
        val missing = checker.onReceive(2)
        assertTrue(missing.isEmpty())
    }

    @Test
    fun `inbound checker detects single gap`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        val missing = checker.onReceive(2)
        assertEquals(listOf(1), missing)
    }

    @Test
    fun `inbound checker detects multiple gaps`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        val missing = checker.onReceive(4)
        assertEquals(3, missing.size)
        assertTrue(missing.contains(1))
        assertTrue(missing.contains(2))
        assertTrue(missing.contains(3))
    }

    @Test
    fun `inbound checker first packet sets baseline`() {
        val checker = InboundSequenceChecker()
        val missing = checker.onReceive(5)
        assertTrue(missing.isEmpty())
    }

    @Test
    fun `inbound checker reset clears state`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        checker.onReceive(1)
        checker.reset()
        val missing = checker.onReceive(10)
        assertTrue(missing.isEmpty())
    }

    @Test
    fun `late packet neither reports a gap nor rewinds`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        assertEquals(listOf(1), checker.onReceive(2))
        assertTrue(checker.onReceive(1).isEmpty())
        assertTrue(checker.onReceive(3).isEmpty())
    }

    @Test
    fun `gap across wraparound`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0xFFFE)
        assertEquals(listOf(0xFFFF, 0), checker.onReceive(1))
    }

    @Test
    fun `huge gap resynchronises instead of flooding`() {
        val checker = InboundSequenceChecker()
        checker.onReceive(0)
        assertTrue(checker.onReceive(1000).isEmpty())
        assertTrue(checker.onReceive(1001).isEmpty())
    }
}
