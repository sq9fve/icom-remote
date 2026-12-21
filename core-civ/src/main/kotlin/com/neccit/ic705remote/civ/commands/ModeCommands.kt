package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.civ.buildCivFrame

fun readMode(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x04)

fun setMode(mode: RadioMode, filter: Int = 1, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x06, data = byteArrayOf(mode.id.toByte(), filter.toByte()))

fun readModeExtended(vfo: Int = 0, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x26, data = byteArrayOf(vfo.toByte()))

fun setModeExtended(vfo: Int = 0, mode: RadioMode, filter: Int = 1, dataMode: Boolean = false, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x26, data = byteArrayOf(vfo.toByte(), mode.id.toByte(), filter.toByte(), if (dataMode) 0x01 else 0x00))

// Filter / bandwidth
fun setFilterWidth(width: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame {
    val d = byteArrayOf(
        ((width shr 8) and 0xFF).toByte(),
        (width and 0xFF).toByte()
    )
    return buildCivFrame(radioAddr, ctrlAddr, 0x1A, 0x03, d)
}

fun setIfShift(shift: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame {
    val d = byteArrayOf(
        ((shift shr 8) and 0xFF).toByte(),
        (shift and 0xFF).toByte()
    )
    return buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x07, d)
}

fun setPbt(pbt1: Int, pbt2: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame {
    val d = byteArrayOf(
        ((pbt1 shr 8) and 0xFF).toByte(),
        (pbt1 and 0xFF).toByte(),
        ((pbt2 shr 8) and 0xFF).toByte(),
        (pbt2 and 0xFF).toByte(),
    )
    return buildCivFrame(radioAddr, ctrlAddr, 0x14, 0x08, d)
}
