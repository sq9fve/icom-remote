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

    suspend fun save(ch: MemoryChannel) = dao.saveUnique(listOf(ch))

    suspend fun replaceAll(profileId: Long, channels: List<MemoryChannel>) = dao.replaceAll(profileId, channels)

    suspend fun delete(ch: MemoryChannel) = dao.delete(ch)

    suspend fun exportJson(profileId: Long): String =
        json.encodeToString(dao.getChannelsForProfile(profileId).first().map { it.toDto() })

    /** Channels with the same number are overwritten; the rest are kept. */
    suspend fun importJson(profileId: Long, text: String): Int {
        val channels = json.decodeFromString<List<MemoryChannelDto>>(text)
            .filter { it.channelNumber in 0..99 && it.frequencyHz > 0 }
            .associateBy { it.channelNumber }.values
            .map { it.toEntity(profileId) }
        dao.saveUnique(channels)
        return channels.size
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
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
