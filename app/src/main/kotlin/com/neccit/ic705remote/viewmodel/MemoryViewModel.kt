package com.neccit.ic705remote.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.data.repository.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val civController: CivController,
) : ViewModel() {

    private val _channels = MutableStateFlow<List<MemoryChannel>>(emptyList())
    val channels: StateFlow<List<MemoryChannel>> = _channels.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow(0)
    val syncProgress: StateFlow<Int> = _syncProgress.asStateFlow()

    private val _errorMessage = MutableStateFlow("")
    val errorMessage: StateFlow<String> = _errorMessage.asStateFlow()

    private var activeProfileId = 0L

    fun loadForProfile(profileId: Long) {
        activeProfileId = profileId
        viewModelScope.launch {
            memoryRepository.getChannels(profileId).collect { list ->
                _channels.value = list
            }
        }
    }

    fun saveChannel(ch: MemoryChannel) {
        viewModelScope.launch {
            memoryRepository.save(ch)
        }
    }

    fun deleteChannel(ch: MemoryChannel) {
        viewModelScope.launch {
            memoryRepository.delete(ch)
        }
    }

    /**
     * Steps through channels 0..99, issues a CI-V select-memory command,
     * waits briefly for the radio state to update, then snapshots frequency + mode.
     */
    fun syncFromRadio(profileId: Long) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncProgress.value = 0

        viewModelScope.launch {
            try {
                memoryRepository.deleteAll(profileId)
                val imported = mutableListOf<MemoryChannel>()

                for (channelNum in 0..99) {
                    // Select the memory channel on the radio; the radio will respond with
                    // the stored frequency/mode which CivController parses into radioState.
                    civController.selectMemoryChannel(channelNum)
                    delay(100L) // allow CI-V round trip

                    val state = civController.radioState.value
                    val ch = MemoryChannel(
                        profileId = profileId,
                        channelNumber = channelNum,
                        name = "CH%03d".format(channelNum),
                        frequencyHz = state.frequencyHz,
                        mode = state.mode.name,
                        filter = state.filter,
                    )
                    imported.add(ch)
                    _syncProgress.value = channelNum + 1
                }

                memoryRepository.saveAll(imported)
                loadForProfile(profileId)
            } catch (e: Exception) {
                _errorMessage.value = "Sync failed: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun exportJson(): String {
        return buildJsonFromCurrentList()
    }

    fun importJson(json: String, profileId: Long) {
        viewModelScope.launch {
            try {
                val count = memoryRepository.importJson(profileId, json)
                loadForProfile(profileId)
                _errorMessage.value = "Imported $count channels"
            } catch (e: Exception) {
                _errorMessage.value = "Import failed: ${e.message}"
            }
        }
    }

    fun tuneToChannel(ch: MemoryChannel) {
        viewModelScope.launch {
            civController.setFrequency(ch.frequencyHz)
            val mode = runCatching { RadioMode.valueOf(ch.mode) }.getOrDefault(RadioMode.USB)
            civController.setMode(mode, ch.filter)
        }
    }

    fun clearError() {
        _errorMessage.value = ""
    }

    private fun buildJsonFromCurrentList(): String {
        val list = _channels.value
        if (list.isEmpty()) return "[]"
        val sb = StringBuilder("[\n")
        list.forEachIndexed { idx, ch ->
            val escapedName = ch.name.replace("\\", "\\\\").replace("\"", "\\\"")
            sb.append(
                """  {"channelNumber":${ch.channelNumber},"name":"$escapedName","frequencyHz":${ch.frequencyHz},"mode":"${ch.mode}","filter":${ch.filter},"toneMode":${ch.toneMode},"toneFreq":${ch.toneFreq},"duplex":${ch.duplex}}"""
            )
            if (idx < list.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("]")
        return sb.toString()
    }
}
