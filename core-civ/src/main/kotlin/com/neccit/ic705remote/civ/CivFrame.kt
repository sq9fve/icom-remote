package com.neccit.ic705remote.civ

data class CivFrame(val bytes: ByteArray) {
    val radioAddr: Int get() = bytes.getOrNull(2)?.toInt()?.and(0xFF) ?: 0
    val ctrlAddr: Int get() = bytes.getOrNull(3)?.toInt()?.and(0xFF) ?: 0
    val command: Int get() = bytes.getOrNull(4)?.toInt()?.and(0xFF) ?: -1
    val subCommand: Int get() = bytes.getOrNull(5)?.toInt()?.and(0xFF) ?: -1

    val dataBytes: ByteArray get() = if (bytes.size > 6) bytes.copyOfRange(6, bytes.size - 1) else byteArrayOf()

    // All bytes from position 5 to the terminator — the full payload for commands with no subcommand
    val payloadBytes: ByteArray get() = if (bytes.size > 5) bytes.copyOfRange(5, bytes.size - 1) else byteArrayOf()

    val isValid: Boolean get() =
        bytes.size >= 5 &&
        bytes[0] == 0xFE.toByte() &&
        bytes[1] == 0xFE.toByte() &&
        bytes.last() == 0xFD.toByte()

    val isAck: Boolean get() = command == 0xFB
    val isNak: Boolean get() = command == 0xFA

    override fun equals(other: Any?): Boolean = other is CivFrame && bytes.contentEquals(other.bytes)
    override fun hashCode(): Int = bytes.contentHashCode()
    override fun toString(): String = "CivFrame(${bytes.joinToString("") { "%02X".format(it) }})"
}

// Build a CI-V frame
fun buildCivFrame(
    radioAddr: Int,
    ctrlAddr: Int,
    command: Int,
    subCommand: Int = -1,
    data: ByteArray = byteArrayOf(),
): CivFrame {
    val payloadSize = 2 + // preamble
            1 + // radio addr
            1 + // ctrl addr
            1 + // command
            (if (subCommand >= 0) 1 else 0) +
            data.size +
            1  // terminator
    val bytes = ByteArray(payloadSize)
    var i = 0
    bytes[i++] = 0xFE.toByte()
    bytes[i++] = 0xFE.toByte()
    bytes[i++] = radioAddr.toByte()
    bytes[i++] = ctrlAddr.toByte()
    bytes[i++] = command.toByte()
    if (subCommand >= 0) bytes[i++] = subCommand.toByte()
    data.forEach { bytes[i++] = it }
    bytes[i] = 0xFD.toByte()
    return CivFrame(bytes)
}

// BCD frequency encoding: 5 bytes, little-endian BCD
// e.g., 14.100.000 Hz = 00 00 01 41 14 (reversed pairs)
fun Long.toFreqBcd(): ByteArray {
    val hz = this
    val digits = "%010d".format(hz)
    val bcd = ByteArray(5)
    for (i in 0 until 5) {
        val lo = digits[9 - i * 2].digitToInt()
        val hi = digits[8 - i * 2].digitToInt()
        bcd[i] = ((hi shl 4) or lo).toByte()
    }
    return bcd
}

// Parse BCD frequency from 5 bytes
fun ByteArray.toFreqHz(): Long {
    if (size < 5) return 0L
    var freq = 0L
    var mul = 1L
    for (i in 0 until 5) {
        val b = this[i].toInt() and 0xFF
        freq += (b and 0x0F) * mul
        mul *= 10
        freq += ((b shr 4) and 0x0F) * mul
        mul *= 10
    }
    return freq
}
