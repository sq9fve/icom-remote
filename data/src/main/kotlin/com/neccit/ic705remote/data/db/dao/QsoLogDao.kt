package com.neccit.ic705remote.data.db.dao

import androidx.room.*
import com.neccit.ic705remote.data.db.entity.QsoLog
import kotlinx.coroutines.flow.Flow

@Dao
interface QsoLogDao {
    @Query("SELECT * FROM qso_log ORDER BY startTimeMs DESC")
    fun getAllLogs(): Flow<List<QsoLog>>

    @Query("SELECT * FROM qso_log WHERE profileId = :profileId ORDER BY startTimeMs DESC")
    fun getLogsForProfile(profileId: Long): Flow<List<QsoLog>>

    @Query("SELECT * FROM qso_log WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QsoLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: QsoLog): Long

    @Update
    suspend fun update(log: QsoLog)

    @Delete
    suspend fun delete(log: QsoLog)

    @Query("DELETE FROM qso_log WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM qso_log ORDER BY startTimeMs DESC")
    suspend fun getAllSnapshot(): List<QsoLog>
}
