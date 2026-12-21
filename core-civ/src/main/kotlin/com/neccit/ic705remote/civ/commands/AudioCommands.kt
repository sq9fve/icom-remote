package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.buildCivFrame

// Level value encoding: 0x0000 = min, 0x0255 = max (BCD-ish, 0-255 range)
private fun levelBytes(value: Int): ByteArray {
    val clamped = value.coerceIn(0, 255)
    return byteArrayOf(((clamped / 100) shl 4 or (clamped % 100 / 10)).toByte(), (clamped % 10).toByte())
}

fun setAfGain(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x01, levelBytes(value))

fun readAfGain(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x01)

fun setRfGain(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x02, levelBytes(value))

fun readRfGain(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x02)

fun setSquelch(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x03, levelBytes(value))

fun setNrLevel(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x06, levelBytes(value))

fun setNbLevel(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x12, levelBytes(value))

fun setMicGain(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x0B, levelBytes(value))

fun setCompLevel(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x0E, levelBytes(value))

fun setRfPower(value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x0A, levelBytes(value))

// Function toggles (0x16 subcommand)
fun setPreamp(level: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x02, byteArrayOf(level.toByte()))

fun setAttenuator(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x11, data = byteArrayOf(if (on) 0x20 else 0x00))

fun setNr(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x40, byteArrayOf(if (on) 0x01 else 0x00))

fun setNb(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x22, byteArrayOf(if (on) 0x01 else 0x00))

fun setNotch(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x41, byteArrayOf(if (on) 0x01 else 0x00))

fun setComp(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x44, byteArrayOf(if (on) 0x01 else 0x00))

fun setVox(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x46, byteArrayOf(if (on) 0x01 else 0x00))

fun setMonitor(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x45, byteArrayOf(if (on) 0x01 else 0x00))

fun setBkIn(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x47, byteArrayOf(if (on) 0x01 else 0x00))

fun setAgc(speed: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x12, byteArrayOf(speed.toByte())) // 0x01=fast, 0x02=mid, 0x03=slow
