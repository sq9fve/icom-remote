package com.neccit.ic705remote.data.db.dao

import androidx.room.*
import com.neccit.ic705remote.data.db.entity.Profile
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY isDefault DESC, lastConnectedAt DESC")
    fun getAllProfiles(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): Profile?

    @Query("SELECT * FROM profiles WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: Profile): Long

    @Update
    suspend fun update(profile: Profile)

    @Delete
    suspend fun delete(profile: Profile)

    @Query("UPDATE profiles SET isDefault = 0")
    suspend fun clearDefaults()

    @Query("UPDATE profiles SET isDefault = 1 WHERE id = :id")
    suspend fun setDefault(id: Long)

    @Transaction
    suspend fun setDefaultProfile(id: Long) {
        clearDefaults()
        setDefault(id)
    }

    @Query("UPDATE profiles SET lastConnectedAt = :time WHERE id = :id")
    suspend fun updateLastConnected(id: Long, time: Long)
}
