package com.neccit.ic705remote.data.repository

import com.neccit.ic705remote.data.db.entity.QsoLog
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT).withZone(ZoneOffset.UTC)
private val TIME = DateTimeFormatter.ofPattern("HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC)

/** Renders finished QSOs as ADIF 3. ADIF requires UTC times and a dot as decimal separator. */
fun buildAdif(logs: List<QsoLog>): String = buildString {
    appendLine("IC-705 Remote log export")
    appendLine(field("ADIF_VER", "3.1.4") + field("PROGRAMID", "IC-705 Remote") + "<EOH>")
    appendLine()
    for (log in logs) {
        if (log.callsign.isBlank()) continue // still in progress
        val start = Instant.ofEpochMilli(log.startTimeMs)
        append(field("CALL", log.callsign))
        append(field("QSO_DATE", DATE.format(start)))
        append(field("TIME_ON", TIME.format(start)))
        if (log.endTimeMs > 0) {
            val end = Instant.ofEpochMilli(log.endTimeMs)
            append(field("QSO_DATE_OFF", DATE.format(end)))
            append(field("TIME_OFF", TIME.format(end)))
        }
        append(field("FREQ", String.format(Locale.ROOT, "%.6f", log.frequencyHz / 1_000_000.0)))
        val (mode, submode) = adifMode(log.mode)
        append(field("MODE", mode))
        append(field("SUBMODE", submode))
        append(field("RST_SENT", log.rstSent))
        append(field("RST_RCVD", log.rstReceived))
        append(field("NAME", log.operatorName))
        append(field("GRIDSQUARE", log.grid))
        append(field("COMMENT", log.comment))
        appendLine("<EOR>")
    }
}

private fun field(name: String, value: String) = if (value.isEmpty()) "" else "<$name:${value.length}>$value "

/** Maps the radio's mode names to ADIF MODE and SUBMODE. */
private fun adifMode(mode: String): Pair<String, String> = when (mode) {
    "USB", "LSB" -> "SSB" to mode
    "CW_R" -> "CW" to ""
    "RTTY_R" -> "RTTY" to ""
    "WFM" -> "FM" to ""
    "DV" -> "DIGITALVOICE" to "DSTAR"
    else -> mode to ""
}
