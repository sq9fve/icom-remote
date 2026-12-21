package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.protocol.CivFrameAssembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CivFrameAssemblerTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun feed(vararg chunks: ByteArray): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        val assembler = CivFrameAssembler()
        chunks.forEach { c -> assembler.feed(c) { out += it } }
        return out
    }

    private val frame = bytes(0xFE, 0xFE, 0xE0, 0xA4, 0xFB, 0xFD)

    @Test
    fun `joins a frame split across packets`() =
        assertArrayEquals(frame, feed(frame.copyOf(3), frame.copyOfRange(3, 6)).single())

    @Test
    fun `splits several frames in one packet`() = assertEquals(2, feed(frame + frame).size)

    @Test
    fun `skips noise, extra preambles and unterminated frames`() {
        assertArrayEquals(frame, feed(bytes(0x00, 0xFD, 0xFE, 0xFE) + frame).single())
        assertArrayEquals(frame, feed(bytes(0xFE, 0xFE, 0xE0, 0xA4, 0x03) + frame).single())
    }

    @Test
    fun `keeps full-size scope frames`() {
        val scope = bytes(0xFE, 0xFE, 0xE0, 0xA4, 0x27, 0x00) + ByteArray(490) + bytes(0xFD)
        assertArrayEquals(scope, feed(scope).single())
    }
}
