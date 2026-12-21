package com.neccit.ic705remote.data.repository

import com.neccit.ic705remote.data.db.dao.QsoLogDao
import com.neccit.ic705remote.data.db.entity.QsoLog
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QsoLogRepository @Inject constructor(private val dao: QsoLogDao) {
    fun getAllLogs(): Flow<List<QsoLog>> = dao.getAllLogs()

    fun getLogsForProfile(profileId: Long): Flow<List<QsoLog>> = dao.getLogsForProfile(profileId)

    suspend fun insert(log: QsoLog): Long = dao.insert(log)

    suspend fun update(log: QsoLog) = dao.update(log)

    suspend fun delete(log: QsoLog) = dao.delete(log)

    suspend fun exportAdif(): String {
        val logs = dao.getAllSnapshot()
        return buildAdif(logs)
    }

    private fun buildAdif(logs: List<QsoLog>): String {
        val sb = StringBuilder()
        sb.appendLine("ADIF Export from IC-705 Remote")
        sb.appendLine("Generated: ${Date()}")
        sb.appendLine("<EOH>")
        sb.appendLine()
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val timeFmt = SimpleDateFormat("HHmmss", Locale.US)
        for (log in logs) {
            val dt = Date(log.startTimeMs)
            sb.append("<QSO_DATE:8>${fmt.format(dt)}")
            sb.append(" <TIME_ON:6>${timeFmt.format(dt)}")
            sb.append(" <CALL:${log.callsign.length}>${log.callsign}")
            sb.append(" <FREQ:${freqStr(log.frequencyHz).length}>${freqStr(log.frequencyHz)}")
            sb.append(" <MODE:${log.mode.length}>${log.mode}")
            sb.append(" <RST_SENT:${log.rstSent.length}>${log.rstSent}")
            sb.append(" <RST_RCVD:${log.rstReceived.length}>${log.rstReceived}")
            if (log.operatorName.isNotEmpty()) sb.append(" <NAME:${log.operatorName.length}>${log.operatorName}")
            if (log.grid.isNotEmpty()) sb.append(" <GRIDSQUARE:${log.grid.length}>${log.grid}")
            if (log.comment.isNotEmpty()) sb.append(" <COMMENT:${log.comment.length}>${log.comment}")
            sb.appendLine(" <EOR>")
        }
        return sb.toString()
    }

    private fun freqStr(hz: Long): String = "%.6f".format(hz / 1_000_000.0)
}
