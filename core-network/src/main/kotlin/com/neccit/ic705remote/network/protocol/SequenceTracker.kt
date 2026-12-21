package com.neccit.ic705remote.network.protocol

import java.util.concurrent.atomic.AtomicInteger

class SequenceTracker(start: Int = 0) {
    private val counter = AtomicInteger(start)

    fun next(): Int = counter.getAndIncrement() and 0xFFFF

    fun peek(): Int = counter.get() and 0xFFFF
}

/** Finds gaps in the radio's 16-bit sequence numbers. */
class InboundSequenceChecker(private val windowSize: Int = 64) {
    private var expectedNext: Int = -1

    /** Returns the sequence numbers skipped just before [seq]. */
    fun onReceive(seq: Int): List<Int> {
        val s = seq and 0xFFFF
        if (expectedNext == -1) {
            expectedNext = (s + 1) and 0xFFFF
            return emptyList()
        }
        val gap = (s - expectedNext) and 0xFFFF
        // Upper half of the range = "behind us": a duplicate, reordered or retransmitted packet.
        if (gap >= 0x8000) return emptyList()

        val first = expectedNext
        expectedNext = (s + 1) and 0xFFFF
        // A gap larger than the window can't be repaired usefully; just resynchronise.
        if (gap == 0 || gap > windowSize) return emptyList()
        return List(gap) { (first + it) and 0xFFFF }
    }

    fun reset() {
        expectedNext = -1
    }
}
