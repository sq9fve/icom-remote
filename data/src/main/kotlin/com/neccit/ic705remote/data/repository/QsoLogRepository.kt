package com.neccit.ic705remote.data.repository

import com.neccit.ic705remote.data.db.dao.QsoLogDao
import com.neccit.ic705remote.data.db.entity.QsoLog
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QsoLogRepository @Inject constructor(private val dao: QsoLogDao) {
    fun getAllLogs(): Flow<List<QsoLog>> = dao.getAllLogs()

    fun getLogsForProfile(profileId: Long): Flow<List<QsoLog>> = dao.getLogsForProfile(profileId)

    suspend fun insert(log: QsoLog): Long = dao.insert(log)

    suspend fun update(log: QsoLog) = dao.update(log)

    suspend fun delete(log: QsoLog) = dao.delete(log)

    suspend fun exportAdif(): String = buildAdif(dao.getAllSnapshot())
}
