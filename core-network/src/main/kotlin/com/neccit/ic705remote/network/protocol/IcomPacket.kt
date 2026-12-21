package com.neccit.ic705remote.network.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

// Icom RS-BA1 UDP protocol — all header fields LE, inner auth fields BE
//
// Common 16-byte header (LE):
// [0-3]  uint32: total packet length
// [4-5]  uint16: packet type
// [6-7]  uint16: sequence number
// [8-11] uint32: sender ID
// [12-15] uint32: remote ID
// [16+]  payload

const val HEADER_SIZE = 16

object PacketType {
    const val DATA           = 0x00  // also used for all auth/large packets
    const val RETRANSMIT     = 0x01
    const val ARE_YOU_THERE  = 0x03
    const val I_AM_HERE      = 0x04
    const val DISCONNECT     = 0x05
    const val ARE_YOU_READY  = 0x06  // client→radio
    const val I_AM_READY     = 0x06  // radio→client (same value)
    const val PING           = 0x07
}

object PacketSize {
    const val CONTROL    = 0x10  // 16: control packets
    const val PING_PKT   = 0x15  // 21
    const val OPEN_CLOSE = 0x16  // 22: CIV open/close
    const val TOKEN      = 0x40  // 64: token confirm/renew/delete
    const val STATUS     = 0x50  // 80: radio parameters
    const val LOGIN_RESP = 0x60  // 96: login response
    const val LOGIN      = 0x80  // 128: login request
    const val CONN_INFO  = 0x90  // 144: connection parameters
}

private const val AUDIO_INNER_HDR = 8  // bytes within payload before audio samples

data class IcomPacket(
    val type: Int,
    val sequence: Int,
    val senderId: Int = 0,
    val remoteId: Int = 0,
    val payload: ByteArray = byteArrayOf(),
) {
    val totalSize: Int get() = HEADER_SIZE + payload.size

    fun toBytes(): ByteArray {
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalSize)
        buf.putShort(type.toShort())
        buf.putShort(sequence.toShort())
        buf.putInt(senderId)
        buf.putInt(remoteId)
        buf.put(payload)
        return buf.array()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IcomPacket) return false
        return type == other.type && sequence == other.sequence &&
                senderId == other.senderId && remoteId == other.remoteId &&
                payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int = 31 * (31 * type + sequence) + payload.contentHashCode()
}

fun ByteArray.toIcomPacket(): IcomPacket? {
    if (size < HEADER_SIZE) return null
    val buf = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    val declaredLen = buf.int
    if (declaredLen < HEADER_SIZE || declaredLen > size) return null
    val type = buf.short.toInt() and 0xFFFF
    val seq  = buf.short.toInt() and 0xFFFF
    val sid  = buf.int
    val rid  = buf.int
    val payload = if (declaredLen > HEADER_SIZE) copyOfRange(HEADER_SIZE, declaredLen) else byteArrayOf()
    return IcomPacket(type, seq, sid, rid, payload)
}

// ─── BE helpers for inner payload fields ──────────────────────────────────────
fun ByteArray.putBEShort(offset: Int, v: Int) {
    this[offset]     = ((v shr 8) and 0xFF).toByte()
    this[offset + 1] = (v and 0xFF).toByte()
}
fun ByteArray.putBEInt(offset: Int, v: Int) {
    this[offset]     = ((v shr 24) and 0xFF).toByte()
    this[offset + 1] = ((v shr 16) and 0xFF).toByte()
    this[offset + 2] = ((v shr 8) and 0xFF).toByte()
    this[offset + 3] = (v and 0xFF).toByte()
}
fun ByteArray.getBEShort(offset: Int): Int =
    ((this[offset].toInt() and 0xFF) shl 8) or (this[offset + 1].toInt() and 0xFF)
fun ByteArray.getBEInt(offset: Int): Int =
    ((this[offset].toInt() and 0xFF) shl 24) or
    ((this[offset + 1].toInt() and 0xFF) shl 16) or
    ((this[offset + 2].toInt() and 0xFF) shl 8) or
    (this[offset + 3].toInt() and 0xFF)

// ─── Password encoding (FT8CN substitution table) ────────────────────────────
private val PASS_TABLE = byteArrayOf(
    0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,
    0x47,0x5d,0x4c,0x42,0x66,0x20,0x23,0x46,0x4e,0x57,0x45,0x3d,0x67,0x76,0x60,0x41,
    0x62,0x39,0x59,0x2d,0x68,0x7e,0x7c,0x65,0x7d,0x49,0x29,0x72,0x73,0x78,0x21,0x6e,
    0x5a,0x5e,0x4a,0x3e,0x71,0x2c,0x2a,0x54,0x3c,0x3a,0x63,0x4f,0x43,0x75,0x27,0x79,
    0x5b,0x35,0x70,0x48,0x6b,0x56,0x6f,0x34,0x32,0x6c,0x30,0x61,0x6d,0x7b,0x2f,0x4b,
    0x64,0x38,0x2b,0x2e,0x50,0x40,0x3f,0x55,0x33,0x37,0x25,0x77,0x24,0x26,0x74,0x6a,
    0x28,0x53,0x4d,0x69,0x22,0x5c,0x44,0x31,0x36,0x58,0x3b,0x7a,0x51,0x5f,0x52,
    0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,
)

fun passCode(s: String): ByteArray {
    val out = ByteArray(16)
    s.toByteArray(Charsets.UTF_8).forEachIndexed { i, b ->
        if (i >= 16) return@forEachIndexed
        var p = (b.toInt() and 0xFF) + i
        if (p > 126) p = 32 + p % 127
        out[i] = if (p < PASS_TABLE.size) PASS_TABLE[p] else 0
    }
    return out
}

// ─── Control packet builders ──────────────────────────────────────────────────
fun buildAreYouTherePkt(senderId: Int, seq: Int): IcomPacket =
    IcomPacket(PacketType.ARE_YOU_THERE, seq, senderId = senderId)

fun buildAreYouReadyPkt(senderId: Int, remoteId: Int): IcomPacket =
    IcomPacket(PacketType.ARE_YOU_READY, 1, senderId = senderId, remoteId = remoteId)

fun buildIAmHerePkt(senderId: Int, seq: Int, remoteId: Int): IcomPacket =
    IcomPacket(PacketType.I_AM_HERE, seq, senderId = senderId, remoteId = remoteId)

fun buildDisconnectPkt(senderId: Int, seq: Int, remoteId: Int): IcomPacket =
    IcomPacket(PacketType.DISCONNECT, seq, senderId = senderId, remoteId = remoteId)

fun buildIdlePkt(senderId: Int, seq: Int, remoteId: Int = 0): IcomPacket =
    IcomPacket(PacketType.DATA, seq, senderId = senderId, remoteId = remoteId)

fun buildPingReplyPkt(senderId: Int, remoteId: Int, pingSeq: Int, pingTime: ByteArray): IcomPacket {
    val payload = ByteArray(5)
    payload[0] = 0x01  // reply=1
    if (pingTime.size >= 4) System.arraycopy(pingTime, 0, payload, 1, 4)
    return IcomPacket(PacketType.PING, pingSeq, senderId = senderId, remoteId = remoteId, payload = payload)
}

fun buildRetransmitPkt(senderId: Int, seq: Int, remoteId: Int, missingSeqs: List<Int>): IcomPacket {
    val payload = ByteArray(2 * missingSeqs.size)
    val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
    missingSeqs.forEach { buf.putShort(it.toShort()) }
    return IcomPacket(PacketType.RETRANSMIT, seq, senderId = senderId, remoteId = remoteId, payload = payload)
}

// ─── Auth packet builders (type=0x00, identified by total size) ───────────────
fun buildLoginPkt(
    senderId: Int, seq: Int, remoteId: Int,
    username: String, password: String,
    innerSeq: Int, localToken: Int, rigToken: Int,
    appName: String = "IC705Remote",
): IcomPacket {
    val p = ByteArray(PacketSize.LOGIN - HEADER_SIZE)  // 112 bytes
    p.putBEShort(2, PacketSize.LOGIN - HEADER_SIZE)    // payloadSize at [2-3]
    p[4] = 0x01; p[5] = 0x00                            // requestReply, requestType
    p.putBEShort(6, innerSeq)
    p.putBEShort(10, localToken)
    p.putBEInt(12, rigToken)
    val uc = passCode(username); System.arraycopy(uc, 0, p, 48, 16)
    val pc = passCode(password); System.arraycopy(pc, 0, p, 64, 16)
    val nc = appName.toByteArray().copyOf(16); System.arraycopy(nc, 0, p, 80, 16)
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

fun buildTokenPkt(
    senderId: Int, seq: Int, remoteId: Int,
    requestType: Int, innerSeq: Int, localToken: Int, rigToken: Int,
): IcomPacket {
    val p = ByteArray(PacketSize.TOKEN - HEADER_SIZE)  // 48 bytes
    p.putBEShort(2, PacketSize.TOKEN - HEADER_SIZE)
    p[4] = 0x01; p[5] = requestType.toByte()
    p.putBEShort(6, innerSeq)
    p.putBEShort(10, localToken)
    p.putBEInt(12, rigToken)
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

const val TOKEN_CONFIRM  = 0x02
const val TOKEN_RENEWAL  = 0x05
const val TOKEN_DELETE   = 0x01

fun buildConnInfoResponsePkt(
    senderId: Int, seq: Int, remoteId: Int,
    innerSeq: Int, localToken: Int, rigToken: Int,
    radioConnInfoRaw: ByteArray,
    rigName: String, username: String,
    localCivPort: Int, localAudioPort: Int,
    sampleRate: Int = 16000,
): IcomPacket {
    val p = ByteArray(PacketSize.CONN_INFO - HEADER_SIZE)  // 128 bytes
    p.putBEShort(2, PacketSize.CONN_INFO - HEADER_SIZE)
    p[4] = 0x01; p[5] = 0x03
    p.putBEShort(6, innerSeq)
    p.putBEShort(10, localToken)
    p.putBEInt(12, rigToken)
    // copy 32 bytes of radio identification from radio's ConnInfo at offset 32
    if (radioConnInfoRaw.size >= 64) System.arraycopy(radioConnInfoRaw, 32, p, 16, 32)
    val rn = rigName.toByteArray().copyOf(32); System.arraycopy(rn, 0, p, 48, 32)
    val uc = passCode(username); System.arraycopy(uc, 0, p, 80, 16)
    p[96] = 0x01; p[97] = 0x01        // rxEnable, txEnable
    p[98] = 0x04; p[99] = 0x04        // rxCodec, txCodec (LPCM 16-bit 1ch)
    p.putBEInt(100, sampleRate)        // rxSampleRate
    p.putBEInt(104, sampleRate)        // txSampleRate
    p.putBEInt(108, localCivPort)      // civPort ← our local CIV port
    p.putBEInt(112, localAudioPort)    // audioPort ← our local audio port
    p.putBEInt(116, 0x96)              // txBuffer (wfView standard)
    p[120] = 0x01                      // convert
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

// ─── CIV packet builders ──────────────────────────────────────────────────────
fun buildOpenClosePkt(senderId: Int, seq: Int, remoteId: Int, civSeq: Int, open: Boolean): IcomPacket {
    val p = ByteArray(PacketSize.OPEN_CLOSE - HEADER_SIZE)  // 6 bytes
    p[0] = 0xC0.toByte()
    p[1] = 0x00; p[2] = 0x01          // LE short = 1
    p.putBEShort(3, civSeq)
    p[5] = if (open) 0x04 else 0x00
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

fun buildCivDataPkt(senderId: Int, seq: Int, remoteId: Int, civSeq: Int, civData: ByteArray): IcomPacket {
    val p = ByteArray(5 + civData.size)
    p[0] = 0xC1.toByte()
    // civDataLen as LE short at [1-2]
    p[1] = (civData.size and 0xFF).toByte()
    p[2] = ((civData.size shr 8) and 0xFF).toByte()
    p.putBEShort(3, civSeq)
    System.arraycopy(civData, 0, p, 5, civData.size)
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

fun ByteArray.extractCivData(): ByteArray? {
    // payload from CIV packet: [0]=0xC1, [1-2]=civLen(LE), [3-4]=civSeq(BE), [5+]=civ
    if (size < 6 || this[0] != 0xC1.toByte()) return null
    val civLen = (this[1].toInt() and 0xFF) or ((this[2].toInt() and 0xFF) shl 8)
    if (5 + civLen > size) return null
    return copyOfRange(5, 5 + civLen)
}

// ─── Audio packet builders ────────────────────────────────────────────────────
fun buildAudioPkt(senderId: Int, seq: Int, remoteId: Int, audioSeq: Int, audioData: ByteArray): IcomPacket {
    val p = ByteArray(AUDIO_INNER_HDR + audioData.size)
    p.putBEShort(0, 0x8197)   // RS-BA1 real-audio ident; 0x8000 = silence/null
    p.putBEShort(2, audioSeq)
    p.putBEShort(6, audioData.size)
    System.arraycopy(audioData, 0, p, 8, audioData.size)
    return IcomPacket(PacketType.DATA, seq, senderId, remoteId, p)
}

fun ByteArray.extractAudioData(): ByteArray? {
    // payload: [0-1]=ident, [2-3]=sendSeq, [4-5]=unused, [6-7]=datalen(BE), [8+]=audio
    if (size < 8) return null
    val dataLen = getBEShort(6)
    if (8 + dataLen > size) return null
    return copyOfRange(8, 8 + dataLen)
}

fun buildPingPkt(senderId: Int, seq: Int, remoteId: Int = 0): IcomPacket {
    val payload = ByteArray(5)
    payload[0] = 0x00  // request
    val t = System.currentTimeMillis()
    payload[1] = ((t shr 24) and 0xFF).toByte()
    payload[2] = ((t shr 16) and 0xFF).toByte()
    payload[3] = ((t shr 8) and 0xFF).toByte()
    payload[4] = (t and 0xFF).toByte()
    return IcomPacket(PacketType.PING, seq, senderId = senderId, remoteId = remoteId, payload = payload)
}
