package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.buildCivFrame

fun setPtt(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x00, byteArrayOf(if (on) 0x01 else 0x00))

fun readPttState(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x00)

fun startTuner(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x01, byteArrayOf(0x02))

fun setTunerThrough(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x01, byteArrayOf(0x00))

fun setTunerOn(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x01, byteArrayOf(0x01))

fun readTunerState(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x1C, 0x01)

// Power on/off - wake-on-CI-V requires preamble bytes first
fun powerOn(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    CivFrame(ByteArray(16) { 0xFE.toByte() } + buildCivFrame(radioAddr, ctrlAddr, 0x18, 0x01).bytes)

fun powerOff(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x18, 0x00)

// Tone / CTCSS / DCS
fun setToneMode(mode: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, 0x42, byteArrayOf(mode.toByte()))

fun setRepeaterShift(shift: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x0F, data = byteArrayOf(shift.toByte()))
