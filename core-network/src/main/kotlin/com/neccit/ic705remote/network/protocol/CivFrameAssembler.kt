package com.neccit.ic705remote.network.protocol

private const val PREAMBLE = 0xFE.toByte()
private const val TERMINATOR = 0xFD.toByte()
private const val MIN_FRAME = 6 // FE FE to from cmd FD

/** Reassembles CI-V frames (FE FE ... FD) from a byte stream. Scope frames are ~500 bytes long. */
class CivFrameAssembler(capacity: Int = 2048) {
    private val buf = ByteArray(capacity)
    private var len = 0

    fun feed(data: ByteArray, onFrame: (ByteArray) -> Unit) {
        for (b in data) {
            if (b == PREAMBLE) {
                // FE never occurs inside a frame, so it always (re)starts one; extra preambles collapse.
                if (len != 1) len = if (len == 2) 1 else 0
                buf[len++] = b
                continue
            }
            if (len < 2) { // noise between frames
                len = 0
                continue
            }
            if (len == buf.size) {
                len = 0
                continue
            }
            buf[len++] = b
            if (b == TERMINATOR) {
                if (len >= MIN_FRAME) onFrame(buf.copyOf(len))
                len = 0
            }
        }
    }
}
