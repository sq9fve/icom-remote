package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.ScopeMode
import com.neccit.ic705remote.civ.buildCivFrame
import com.neccit.ic705remote.civ.toFreqBcd

fun setScopeOn(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x10, byteArrayOf(if (on) 1 else 0))

fun setScopeDataOutput(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x11, byteArrayOf(if (on) 1 else 0))

fun setScopeMode(mode: ScopeMode, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x14, byteArrayOf(0, mode.id.toByte()))

/** Center-mode span, given as +/- [halfSpanHz]. */
fun setScopeSpan(halfSpanHz: Long, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x27, 0x15, byteArrayOf(0) + halfSpanHz.toFreqBcd())
