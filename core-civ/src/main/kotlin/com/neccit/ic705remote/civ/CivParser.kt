package com.neccit.ic705remote.civ

sealed interface CivResponse {
    data class Frequency(val hz: Long, val vfo: Int = 0) : CivResponse
    data class Mode(val mode: RadioMode, val filter: Int) : CivResponse
    data class Meter(val type: MeterType, val rawValue: Int) : CivResponse
    data class Level(val type: LevelType, val value: Int) : CivResponse
    data class PttState(val on: Boolean, val dataMode: Boolean = false) : CivResponse
    data class MemoryChannel(val channel: Int, val data: ByteArray) : CivResponse {
        override fun equals(other: Any?) = other is MemoryChannel && channel == other.channel && data.contentEquals(other.data)
        override fun hashCode() = 31 * channel + data.contentHashCode()
    }
    data class ScopeData(val data: ByteArray) : CivResponse {
        override fun equals(other: Any?) = other is ScopeData && data.contentEquals(other.data)
        override fun hashCode() = data.contentHashCode()
    }
    data class ModeExtended(val vfo: Int, val mode: RadioMode, val filter: Int, val dataMode: Boolean) : CivResponse
    data class Ack(val command: Int, val subCommand: Int) : CivResponse
    data class Nak(val command: Int, val subCommand: Int) : CivResponse
    data class Raw(val frame: CivFrame) : CivResponse
}

enum class RadioMode(val id: Int) {
    LSB(0x00), USB(0x01), AM(0x02), CW(0x03), RTTY(0x04),
    FM(0x05), WFM(0x06), CW_R(0x07), RTTY_R(0x08), DV(0x17);
    companion object {
        fun fromId(id: Int): RadioMode = entries.firstOrNull { it.id == id } ?: LSB
    }
}

enum class MeterType { S_METER, PWR, SWR, ALC, COMP, VD, ID }
enum class LevelType { RF_GAIN, AF_GAIN, SQL, NR, NB, MIC, COMP, RF_POWER, IF_SHIFT }

class CivParser(
    private val radioAddr: Int = 0xA4,
    private val ctrlAddr: Int = 0xE0,
) {
    fun parse(frame: CivFrame): CivResponse {
        if (!frame.isValid) return CivResponse.Raw(frame)
        if (frame.isAck) return CivResponse.Ack(frame.command, frame.subCommand)
        if (frame.isNak) return CivResponse.Nak(frame.command, frame.subCommand)

        // Commands 0x00,0x03,0x04,0x06 have no subcommand — payload starts at bytes[5]
        val payload = frame.payloadBytes
        val data = frame.dataBytes  // bytes[6..] — used for commands that DO have a subcommand
        return when (frame.command) {
            0x00 -> CivResponse.Frequency(payload.toFreqHz(), vfo = 0)
            0x03 -> CivResponse.Frequency(payload.toFreqHz(), vfo = 0)
            0x04 -> if (payload.isNotEmpty()) CivResponse.Mode(RadioMode.fromId(payload[0].toInt() and 0xFF), payload.getOrNull(1)?.toInt()?.and(0xFF) ?: 1) else CivResponse.Raw(frame)
            0x06 -> if (payload.isNotEmpty()) CivResponse.Mode(RadioMode.fromId(payload[0].toInt() and 0xFF), payload.getOrNull(1)?.toInt()?.and(0xFF) ?: 1) else CivResponse.Raw(frame)
            0x14 -> parseLevelResponse(frame, frame.subCommand, data)
            0x15 -> parseMeterResponse(frame, frame.subCommand, data)
            0x1C -> when (frame.subCommand) {
                0x00 -> if (data.isNotEmpty()) CivResponse.PttState(data[0].toInt() != 0, data.getOrNull(1)?.toInt() == 0x01) else CivResponse.Raw(frame)
                else -> CivResponse.Raw(frame)
            }
            0x25 -> {
                // 0x25 has no subcommand: payload = [vfo(1)] [BCD(5)]
                val vfo = if (payload.isNotEmpty()) payload[0].toInt() and 0xFF else 0
                val freqBytes = if (payload.size >= 6) payload.copyOfRange(1, 6) else byteArrayOf()
                CivResponse.Frequency(freqBytes.toFreqHz(), vfo)
            }
            0x26 -> {
                val vfo = if (payload.isNotEmpty()) payload[0].toInt() and 0xFF else 0
                if (payload.size >= 3) {
                    val mode = RadioMode.fromId(payload[1].toInt() and 0xFF)
                    val filter = payload[2].toInt() and 0xFF
                    val dm = if (payload.size >= 4) payload[3].toInt() != 0 else false
                    CivResponse.ModeExtended(vfo, mode, filter, dm)
                } else CivResponse.Raw(frame)
            }
            0x27 -> CivResponse.ScopeData(data)
            else -> CivResponse.Raw(frame)
        }
    }

    private fun parseMeterResponse(frame: CivFrame, sub: Int, data: ByteArray): CivResponse {
        if (data.isEmpty()) return CivResponse.Raw(frame)
        // IC-705 sends meter values little-endian (LSB first)
        val raw = (data[0].toInt() and 0xFF) or ((data.getOrElse(1) { 0 }.toInt() and 0xFF) shl 8)
        val type = when (sub) {
            0x02 -> MeterType.S_METER
            0x11 -> MeterType.PWR
            0x12 -> MeterType.SWR
            0x13 -> MeterType.ALC
            0x14 -> MeterType.COMP
            0x15 -> MeterType.VD
            0x16 -> MeterType.ID
            else -> MeterType.S_METER
        }
        return CivResponse.Meter(type, raw)
    }

    private fun parseLevelResponse(frame: CivFrame, sub: Int, data: ByteArray): CivResponse {
        if (data.isEmpty()) return CivResponse.Raw(frame)
        // IC-705 sends level values little-endian (LSB first)
        val value = (data[0].toInt() and 0xFF) or ((data.getOrElse(1) { 0 }.toInt() and 0xFF) shl 8)
        val type = when (sub) {
            0x01 -> LevelType.AF_GAIN
            0x02 -> LevelType.RF_GAIN
            0x03 -> LevelType.SQL
            0x06 -> LevelType.NB
            0x07 -> LevelType.NR
            0x0B -> LevelType.MIC
            0x0E -> LevelType.COMP
            0x0A -> LevelType.RF_POWER
            0x09 -> LevelType.IF_SHIFT
            else -> LevelType.AF_GAIN
        }
        return CivResponse.Level(type, value)
    }
}
