package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.protocol.HEADER_SIZE
import com.neccit.ic705remote.network.protocol.IcomPacket
import com.neccit.ic705remote.network.protocol.PacketSize
import com.neccit.ic705remote.network.protocol.PacketType
import com.neccit.ic705remote.network.protocol.buildAreYouTherePkt
import com.neccit.ic705remote.network.protocol.buildLoginPkt
import com.neccit.ic705remote.network.protocol.buildIdlePkt
import com.neccit.ic705remote.network.protocol.passCode
import com.neccit.ic705remote.network.protocol.toIcomPacket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PacketParserTest {

    @Test
    fun `are-you-there packet encodes to correct length`() {
        val pkt = buildAreYouTherePkt(senderId = 0x01020304, seq = 1)
        val bytes = pkt.toBytes()
        assertEquals(HEADER_SIZE, bytes.size)
    }

    @Test
    fun `are-you-there packet has correct type byte`() {
        val pkt = buildAreYouTherePkt(senderId = 0, seq = 0)
        val bytes = pkt.toBytes()
        // type is LE short at bytes[4-5]; low byte at [4]
        assertEquals(PacketType.ARE_YOU_THERE, bytes[4].toInt() and 0xFF)
    }

    @Test
    fun `packet round-trips through bytes`() {
        val original = IcomPacket(
            type = PacketType.DATA,
            sequence = 42,
            senderId = 0xDEADBEEF.toInt(),
            remoteId = 0x12345678,
            payload = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(), 0x03, 0xFD.toByte()),
        )
        val bytes = original.toBytes()
        val parsed = bytes.toIcomPacket()
        assertNotNull(parsed)
        assertEquals(original.type, parsed!!.type)
        assertEquals(original.sequence, parsed.sequence)
        assertEquals(original.senderId, parsed.senderId)
        assertEquals(original.remoteId, parsed.remoteId)
        assertArrayEquals(original.payload, parsed.payload)
    }

    @Test
    fun `packet too short returns null`() {
        val result = byteArrayOf(0x04, 0x00, 0x00).toIcomPacket()
        assertNull(result)
    }

    @Test
    fun `login packet has correct size`() {
        val pkt = buildLoginPkt(
            senderId = 0x01020304,
            seq = 1,
            remoteId = 0,
            username = "admin",
            password = "test1234",
            innerSeq = 0x30,
            localToken = 0x1234,
            rigToken = 0,
        )
        val bytes = pkt.toBytes()
        assertEquals(PacketSize.LOGIN, bytes.size)
    }

    @Test
    fun `passCode returns 16 bytes`() {
        val result = passCode("test1234")
        assertEquals(16, result.size)
    }

    @Test
    fun `passCode empty returns 16 zero bytes`() {
        val result = passCode("")
        assertEquals(16, result.size)
        // empty string means no bytes encoded, all remain 0
        for (b in result) assertEquals(0, b.toInt())
    }

    @Test
    fun `sequence number wraps at 0xFFFF`() {
        val pkt = IcomPacket(PacketType.PING, 0xFFFF, senderId = 0)
        val bytes = pkt.toBytes()
        val parsed = bytes.toIcomPacket()!!
        assertEquals(0xFFFF, parsed.sequence)
    }

    @Test
    fun `length field in header is 4-byte LE int matching packet size`() {
        val payload = ByteArray(32) { it.toByte() }
        val pkt = IcomPacket(PacketType.DATA, 0, payload = payload)
        val bytes = pkt.toBytes()
        // LE int32 at bytes[0..3]
        val declaredLen = (bytes[0].toInt() and 0xFF) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF) shl 16) or
            ((bytes[3].toInt() and 0xFF) shl 24)
        assertEquals(bytes.size, declaredLen)
    }

    @Test
    fun `idle packet is exactly 16 bytes`() {
        val pkt = buildIdlePkt(0, 0)
        assertEquals(HEADER_SIZE, pkt.toBytes().size)
    }
}
