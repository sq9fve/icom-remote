package com.neccit.ic705remote.civ

/** Encodes 0..9999 as two BCD bytes, most significant first (255 -> 02 55). */
fun Int.toBcd2(): ByteArray {
    val v = coerceIn(0, 9999)
    return byteArrayOf(bcdByte(v / 100), bcdByte(v % 100))
}

fun bcdByte(v: Int): Byte = ((v / 10 shl 4) or (v % 10)).toByte()

fun Byte.fromBcd(): Int = ((toInt() shr 4) and 0x0F) * 10 + (toInt() and 0x0F)

/** Decodes BCD bytes, most significant first (01 20 -> 120). */
fun ByteArray.fromBcd(): Int = fold(0) { acc, b -> acc * 100 + b.fromBcd() }
