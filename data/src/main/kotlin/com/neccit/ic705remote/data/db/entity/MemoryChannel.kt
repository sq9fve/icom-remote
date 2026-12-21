package com.neccit.ic705remote.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "memory_channels")
data class MemoryChannel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val channelNumber: Int,
    val name: String = "",
    val frequencyHz: Long,
    val mode: String,
    val filter: Int = 1,
    val toneMode: Int = 0,
    val toneFreq: Float = 88.5f,
    val duplex: Int = 0,
    val rawBytes: ByteArray = byteArrayOf(),
) {
    override fun equals(other: Any?) = other is MemoryChannel && id == other.id
    override fun hashCode() = id.hashCode()
}
