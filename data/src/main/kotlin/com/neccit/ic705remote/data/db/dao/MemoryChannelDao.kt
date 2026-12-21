package com.neccit.ic705remote.data.db.dao

import androidx.room.*
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryChannelDao {
    @Query("SELECT * FROM memory_channels WHERE profileId = :profileId ORDER BY channelNumber ASC")
    fun getChannelsForProfile(profileId: Long): Flow<List<MemoryChannel>>

    @Query("SELECT * FROM memory_channels WHERE profileId = :profileId AND channelNumber = :ch LIMIT 1")
    suspend fun getChannel(profileId: Long, ch: Int): MemoryChannel?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(channel: MemoryChannel): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<MemoryChannel>)

    @Update
    suspend fun update(channel: MemoryChannel)

    @Delete
    suspend fun delete(channel: MemoryChannel)

    @Query("DELETE FROM memory_channels WHERE profileId = :profileId")
    suspend fun deleteAll(profileId: Long)
}
