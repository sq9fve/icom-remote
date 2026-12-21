package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.buildCivFrame

fun readSmeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x02)

fun readPwrMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x11)

fun readSwrMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x12)

fun readAlcMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x13)

fun readCompMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x14)

fun readVdMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x15)

fun readIdMeter(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x15, 0x16)

// S-meter raw value to S-unit string (0x0000-0x0120 range per Icom spec)
fun Int.toSMeterString(): String {
    // 0x0000 = S0, 0x00A0 = S9, 0x0120 = S9+60dB
    return when {
        this >= 0x0120 -> "S9+60"
        this >= 0x0100 -> "S9+40"
        this >= 0x00E0 -> "S9+20"
        this >= 0x00C0 -> "S9+10"
        this >= 0x00A0 -> "S9"
        else -> {
            val s = (this * 9.0 / 0x00A0).toInt().coerceIn(0, 9)
            "S$s"
        }
    }
}

// PWR meter raw to watts (0x0000-0x0143, 5W radio max = 10W burst)
fun Int.toPowerWatts(): Float = (this / 0x0143.toFloat()) * 10f
