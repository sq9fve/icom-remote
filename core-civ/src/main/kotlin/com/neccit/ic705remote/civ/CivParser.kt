package com.neccit.ic705remote.civ

sealed interface CivResponse {
    data class Frequency(val hz: Long, val vfo: Int = 0) : CivResponse
    data class Mode(val mode: RadioMode, val filter: Int) : CivResponse
    data class ModeExtended(val vfo: Int, val mode: RadioMode, val filter: Int, val dataMode: Boolean) : CivResponse
    data class Meter(val type: MeterType, val rawValue: Int) : CivResponse
    data class Level(val type: LevelType, val value: Int) : CivResponse
    data class Function(val type: FunctionType, val value: Int) : CivResponse
    data class Attenuator(val on: Boolean) : CivResponse
    data class Split(val on: Boolean) : CivResponse
    data class PttState(val on: Boolean) : CivResponse
    data class TunerState(val on: Boolean, val tuning: Boolean) : CivResponse
    class ScopeData(val data: ByteArray) : CivResponse
    data object Ack : CivResponse
    data object Nak : CivResponse
    data class Raw(val frame: CivFrame) : CivResponse
}

enum class RadioMode(val id: Int) {
    LSB(0x00), USB(0x01), AM(0x02), CW(0x03), RTTY(0x04),
    FM(0x05), WFM(0x06), CW_R(0x07), RTTY_R(0x08), DV(0x17);

    val label: String get() = name.replace('_', '-')

    companion object {
        fun fromId(id: Int): RadioMode? = entries.firstOrNull { it.id == id }
    }
}

/** Sub-commands of 0x15. */
enum class MeterType(val sub: Int) {
    S_METER(0x02), PWR(0x11), SWR(0x12), ALC(0x13), COMP(0x14), VD(0x15), ID(0x16)
}

/** Sub-commands of 0x14; values are 0..255. */
enum class LevelType(val sub: Int) {
    AF_GAIN(0x01), RF_GAIN(0x02), SQL(0x03), NR(0x06), RF_POWER(0x0A), MIC(0x0B), COMP(0x0E), NB(0x12)
}

/** Sub-commands of 0x16. */
enum class FunctionType(val sub: Int) {
    PREAMP(0x02), AGC(0x12), NB(0x22), NR(0x40), NOTCH(0x41), COMP(0x44), MONITOR(0x45), VOX(0x46), BK_IN(0x47)
}

class CivParser {
    /** Anything unknown or malformed is returned as [CivResponse.Raw], never guessed at. */
    fun parse(frame: CivFrame): CivResponse {
        if (!frame.isValid) return CivResponse.Raw(frame)
        if (frame.isAck) return CivResponse.Ack
        if (frame.isNak) return CivResponse.Nak

        val payload = frame.payloadBytes // everything after the command
        val data = frame.dataBytes       // everything after the sub-command
        return when (frame.command) {
            // 00/01 are unsolicited "transceive" updates; 03/04 answer our reads
            0x00, 0x03 -> if (payload.size >= 5) CivResponse.Frequency(payload.toFreqHz()) else null
            0x01, 0x04 -> payload.getOrNull(0)?.let { mode(it) }?.let {
                CivResponse.Mode(it, payload.getOrNull(1)?.toInt() ?: 1)
            }
            0x0F -> when (payload.getOrNull(0)?.toInt()) {
                0x00 -> CivResponse.Split(false)
                0x01 -> CivResponse.Split(true)
                else -> null // 10..12 = repeater shift
            }
            0x11 -> payload.getOrNull(0)?.let { CivResponse.Attenuator(it.toInt() != 0) }
            0x14 -> LevelType.entries.firstOrNull { it.sub == frame.subCommand }
                ?.takeIf { data.size == 2 }?.let { CivResponse.Level(it, data.fromBcd()) }
            0x15 -> MeterType.entries.firstOrNull { it.sub == frame.subCommand }
                ?.takeIf { data.size == 2 }?.let { CivResponse.Meter(it, data.fromBcd()) }
            0x16 -> FunctionType.entries.firstOrNull { it.sub == frame.subCommand }
                ?.takeIf { data.isNotEmpty() }?.let { CivResponse.Function(it, data[0].fromBcd()) }
            0x1C -> data.getOrNull(0)?.toInt()?.let { v ->
                when (frame.subCommand) {
                    0x00 -> CivResponse.PttState(v != 0)
                    0x01 -> CivResponse.TunerState(on = v != 0, tuning = v == 2)
                    else -> null
                }
            }
            0x25 -> if (payload.size >= 6) {
                CivResponse.Frequency(payload.copyOfRange(1, 6).toFreqHz(), payload[0].toInt())
            } else null
            // vfo, mode, data mode, filter
            0x26 -> if (payload.size >= 4) mode(payload[1])?.let {
                CivResponse.ModeExtended(payload[0].toInt(), it, payload[3].toInt(), payload[2].toInt() != 0)
            } else null
            0x27 -> if (frame.subCommand == 0x00) CivResponse.ScopeData(data) else null
            else -> null
        } ?: CivResponse.Raw(frame)
    }

    private fun mode(b: Byte) = RadioMode.fromId(b.toInt() and 0xFF)
}
