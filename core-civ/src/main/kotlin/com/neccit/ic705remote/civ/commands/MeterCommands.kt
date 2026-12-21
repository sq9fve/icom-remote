package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.MeterType
import com.neccit.ic705remote.civ.buildCivFrame

const val S9_RAW = 120
const val S9_PLUS_60_RAW = 241

fun readMeter(type: MeterType, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, type.sub)

/** S-meter reading as text: 0 = S0, 120 = S9, 241 = S9+60 dB. */
fun Int.toSMeterString(): String {
    if (this < S9_RAW) return "S${(this * 9 / S9_RAW).coerceAtLeast(0)}"
    val over = ((this - S9_RAW) * 6 / (S9_PLUS_60_RAW - S9_RAW)).coerceAtMost(6) * 10
    return if (over == 0) "S9" else "S9+$over"
}

/** SWR reading, interpolated between the calibration points in the CI-V reference. */
fun Int.toSwr(): Float {
    val points = listOf(0 to 1f, 48 to 1.5f, 80 to 2f, 120 to 3f)
    for ((lo, hi) in points.zipWithNext()) {
        if (this <= hi.first) {
            return lo.second + (this - lo.first).coerceAtLeast(0) * (hi.second - lo.second) / (hi.first - lo.first)
        }
    }
    return Float.POSITIVE_INFINITY
}
