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
    // Compares contents: with an id-only check StateFlow would swallow edits to a channel.
    override fun equals(other: Any?) = other is MemoryChannel &&
        id == other.id && profileId == other.profileId && channelNumber == other.channelNumber &&
        name == other.name && frequencyHz == other.frequencyHz && mode == other.mode &&
        filter == other.filter && toneMode == other.toneMode && toneFreq == other.toneFreq &&
        duplex == other.duplex && rawBytes.contentEquals(other.rawBytes)

    override fun hashCode() = 31 * id.hashCode() + frequencyHz.hashCode()
}
