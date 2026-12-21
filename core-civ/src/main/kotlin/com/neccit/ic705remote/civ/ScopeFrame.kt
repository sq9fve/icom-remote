package com.neccit.ic705remote.civ

enum class ScopeMode(val id: Int, val label: String) {
    CENTER(0, "Center"), FIXED(1, "Fixed"), SCROLL_C(2, "Scroll-C"), SCROLL_F(3, "Scroll-F");
}

/** One complete sweep. Amplitudes are 0..[MAX_AMPLITUDE]. */
class ScopeFrame(val startHz: Long, val endHz: Long, val amplitudes: ByteArray, val mode: ScopeMode = ScopeMode.CENTER) {
    companion object {
        const val MAX_AMPLITUDE = 160
    }
}

/**
 * Decodes 27 00 waveform data. Payload after the sub-command:
 * receiver, division, division count, then in division 1: mode, 2 x BCD frequency, out-of-range
 * flag. Over the network the radio normally sends the whole sweep as a single division.
 */
class ScopeAssembler {
    private var startHz = 0L
    private var endHz = 0L
    private var mode = ScopeMode.CENTER
    private var wave = ByteArray(0)
    private var nextDivision = 1

    fun feed(data: ByteArray): ScopeFrame? {
        if (data.size < 3 || data[0].toInt() != 0) return null // sub receiver is not displayed
        val division = data[1].fromBcd()
        val count = data[2].fromBcd()
        if (division == 1) {
            if (data.size < HEADER_SIZE) return null
            val a = data.copyOfRange(4, 9).toFreqHz()
            val b = data.copyOfRange(9, 14).toFreqHz()
            mode = ScopeMode.entries.firstOrNull { it.id == data[3].toInt() } ?: ScopeMode.FIXED
            val centered = mode == ScopeMode.CENTER
            startHz = if (centered) a - b else a // center mode sends center and half-span
            endHz = if (centered) a + b else b
            wave = data.copyOfRange(HEADER_SIZE, data.size)
        } else {
            if (division != nextDivision) {
                nextDivision = 1
                return null
            }
            wave += data.copyOfRange(3, data.size)
        }
        if (division < count) {
            nextDivision = division + 1
            return null
        }
        nextDivision = 1
        return if (wave.isEmpty() || endHz <= startHz) null else ScopeFrame(startHz, endHz, wave, mode)
    }

    private companion object {
        const val HEADER_SIZE = 15
    }
}
