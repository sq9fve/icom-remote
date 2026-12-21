package com.neccit.ic705remote.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val controlPort: Int = 50001,
    val serialPort: Int = 50002,
    val audioPort: Int = 50003,
    val username: String,
    val encryptedPassword: String, // encrypted via EncryptedSharedPreferences key
    val model: String = "IC-705",
    val civAddress: Int = 0xA4,
    val audioCodecPref: String = "AUTO",
    val jitterBufferMs: Int = 60,
    val isDefault: Boolean = false,
    val lastConnectedAt: Long = 0,
)
