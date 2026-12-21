package com.neccit.ic705remote.civ.commands

import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.civ.buildCivFrame
import com.neccit.ic705remote.civ.toFreqBcd

fun readFrequency(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x03)

fun setFrequency(hz: Long, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x05, data = hz.toFreqBcd())

fun readVfoFrequency(vfo: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x25, data = byteArrayOf(vfo.toByte()))

fun setVfoFrequency(vfo: Int, hz: Long, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame {
    val data = ByteArray(6)
    data[0] = vfo.toByte()
    hz.toFreqBcd().copyInto(data, 1)
    return buildCivFrame(radioAddr, ctrlAddr, 0x25, data = data)
}

fun selectVfo(vfo: Int, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x07, data = byteArrayOf(vfo.toByte()))

fun equalizeVfo(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x07, data = byteArrayOf(0xA0.toByte()))

fun swapVfo(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x07, data = byteArrayOf(0xB0.toByte()))

fun setSplit(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x0F, data = byteArrayOf(if (on) 0x01 else 0x00))

fun readSplit(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x0F)

/** Switches from memory mode back to VFO mode. */
fun selectVfoMode(radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x07)

fun setRit(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x21, 0x01, byteArrayOf(if (on) 0x01 else 0x00))

fun setXit(on: Boolean, radioAddr: Int = 0xA4, ctrlAddr: Int = 0xE0): CivFrame =
    buildCivFrame(radioAddr, ctrlAddr, 0x21, 0x02, byteArrayOf(if (on) 0x01 else 0x00))
