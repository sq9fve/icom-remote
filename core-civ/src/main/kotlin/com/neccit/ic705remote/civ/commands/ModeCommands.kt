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
    buildCivFrame(radioAddr, ctrlAddr, 0x26, data = byteArrayOf(vfo.toByte(), mode.id.toByte(), if (dataMode) 0x01 else 0x00, filter.toByte()))
