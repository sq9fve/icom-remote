package com.neccit.ic705remote.data.repository

import com.neccit.ic705remote.data.db.dao.MemoryChannelDao
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MemoryRepository @Inject constructor(private val dao: MemoryChannelDao) {
    fun getChannels(profileId: Long): Flow<List<MemoryChannel>> = dao.getChannelsForProfile(profileId)

    suspend fun save(ch: MemoryChannel): Long = dao.insert(ch)

    suspend fun saveAll(channels: List<MemoryChannel>) = dao.insertAll(channels)

    suspend fun delete(ch: MemoryChannel) = dao.delete(ch)

    suspend fun deleteAll(profileId: Long) = dao.deleteAll(profileId)

    suspend fun exportJson(profileId: Long): String {
        val channels = dao.getChannelsForProfile(profileId).first()
        val dtos = channels.map { it.toDto() }
        return Json.encodeToString(dtos)
    }

    suspend fun importJson(profileId: Long, json: String): Int {
        val dtos = Json.decodeFromString<List<MemoryChannelDto>>(json)
        val channels = dtos.map { it.toEntity(profileId) }
        dao.insertAll(channels)
        return channels.size
    }
}

@Serializable
data class MemoryChannelDto(
    val channelNumber: Int,
    val name: String = "",
    val frequencyHz: Long,
    val mode: String,
    val filter: Int = 1,
    val toneMode: Int = 0,
    val toneFreq: Float = 88.5f,
    val duplex: Int = 0,
)

fun MemoryChannel.toDto() = MemoryChannelDto(
    channelNumber, name, frequencyHz, mode, filter, toneMode, toneFreq, duplex
)

fun MemoryChannelDto.toEntity(profileId: Long) = MemoryChannel(
    profileId = profileId,
    channelNumber = channelNumber,
    name = name,
    frequencyHz = frequencyHz,
    mode = mode,
    filter = filter,
    toneMode = toneMode,
    toneFreq = toneFreq,
    duplex = duplex,
)
