package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.buildCivFrame

fun selectMemoryChannel(channel: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x08, data = byteArrayOf(
        ((channel / 10) shl 4 or (channel % 10)).toByte(),
        0x00
    ))

fun readMemoryChannel(channel: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x0A, data = byteArrayOf(
        ((channel / 10) shl 4 or (channel % 10)).toByte(),
        0x00
    ))

fun writeMemoryChannel(channel: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x09, data = byteArrayOf(
        ((channel / 10) shl 4 or (channel % 10)).toByte(),
        0x00
    ))

fun setScopeMode(mode: Int, span: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame {
    val data = byteArrayOf(mode.toByte(), span.toByte())
    return buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x10, data)
}

fun startScopeStream(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x00)

fun stopScopeStream(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x00, byteArrayOf(0x00))
