package com.neccit.ic705remote.network.protocol

import java.util.concurrent.atomic.AtomicInteger

class SequenceTracker {
    private val counter = AtomicInteger(0)

    fun next(): Int = counter.getAndIncrement() and 0xFFFF

    fun peek(): Int = counter.get() and 0xFFFF
}

class InboundSequenceChecker(private val windowSize: Int = 64) {
    private var expectedNext: Int = -1
    private val received = ArrayDeque<Int>()

    fun onReceive(seq: Int): List<Int> {
        val s = seq and 0xFFFF
        if (expectedNext == -1) {
            expectedNext = (s + 1) and 0xFFFF
            received.addLast(s)
            return emptyList()
        }
        val missing = mutableListOf<Int>()
        var cur = expectedNext
        while (cur != s) {
            if (!received.contains(cur)) missing.add(cur)
            cur = (cur + 1) and 0xFFFF
            if (missing.size > windowSize) break
        }
        received.addLast(s)
        while (received.size > windowSize * 2) received.removeFirst()
        expectedNext = (s + 1) and 0xFFFF
        return missing
    }

    fun reset() {
        expectedNext = -1
        received.clear()
    }
}
