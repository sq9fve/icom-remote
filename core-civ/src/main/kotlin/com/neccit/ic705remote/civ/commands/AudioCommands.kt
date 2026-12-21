package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.FunctionType
import com.neccit.ic705remote.civ.LevelType
import com.neccit.ic705remote.civ.bcdByte
import com.neccit.ic705remote.civ.buildCivFrame
import com.neccit.ic705remote.civ.toBcd2

fun setLevel(type: LevelType, value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, type.sub, value.coerceIn(0, 255).toBcd2())

fun readLevel(type: LevelType, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x14, type.sub)

/** On/off functions take 0/1, preamp 0..2, AGC 1 = fast, 2 = mid, 3 = slow. */
fun setFunction(type: FunctionType, value: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, type.sub, byteArrayOf(bcdByte(value)))

fun readFunction(type: FunctionType, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x16, type.sub)

fun setAttenuator(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x11, data = byteArrayOf(if (on) 0x20 else 0x00))

fun readAttenuator(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x11)
