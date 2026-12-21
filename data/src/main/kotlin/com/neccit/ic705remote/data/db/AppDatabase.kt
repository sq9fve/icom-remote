package com.neccit.ic705remote.data.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import com.neccit.ic705remote.data.db.dao.MemoryChannelDao
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.dao.QsoLogDao
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.db.entity.QsoLog

@Database(
    entities = [Profile::class, MemoryChannel::class, QsoLog::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun memoryChannelDao(): MemoryChannelDao
    abstract fun qsoLogDao(): QsoLogDao

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "ic705_remote.db",
        )
            // Only pre-release version 1 may be wiped; later upgrades need a Migration so the QSO log survives.
            .fallbackToDestructiveMigrationFrom(1)
            .build()
    }
}
