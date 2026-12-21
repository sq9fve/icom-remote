package com.neccit.ic705remote.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.data.repository.MemoryRepository
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import javax.inject.Inject

const val MEMORY_CHANNELS = 100

/** All profiles share one list; the column exists in the schema but was never exposed in the UI. */
private const val SHARED_PROFILE_ID = 0L

@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val repository: MemoryRepository,
    private val civController: CivController,
    private val session: Ic705Session,
) : ViewModel() {

    /** Null until loaded. */
    val channels: StateFlow<List<MemoryChannel>?> = repository.getChannels(SHARED_PROFILE_ID)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Channels read so far, or null when no sync is running. */
    private val _syncProgress = MutableStateFlow<Int?>(null)
    val syncProgress: StateFlow<Int?> = _syncProgress.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    fun saveChannel(ch: MemoryChannel) {
        viewModelScope.launch { repository.save(ch) }
    }

    fun deleteChannel(ch: MemoryChannel) {
        viewModelScope.launch { repository.delete(ch) }
    }

    /** Reads every channel from the radio. The stored list is replaced only if the whole read succeeds. */
    fun syncFromRadio() {
        if (_syncProgress.value != null) return
        if (session.state.value !is SessionState.Streaming) {
            _message.value = "Connect to the radio first"
            return
        }
        _syncProgress.value = 0
        viewModelScope.launch {
            try {
                val names = channels.value.orEmpty().associate { it.channelNumber to it.name }
                val found = mutableListOf<MemoryChannel>()
                for (number in 0 until MEMORY_CHANNELS) {
                    if (session.state.value !is SessionState.Streaming) {
                        _message.value = "Connection lost during sync; the saved channels were kept"
                        return@launch
                    }
                    civController.readMemory(number)?.let { slot ->
                        found += MemoryChannel(
                            profileId = SHARED_PROFILE_ID,
                            channelNumber = number,
                            name = names[number].orEmpty(),
                            frequencyHz = slot.frequencyHz,
                            mode = slot.mode.name,
                            filter = slot.filter,
                        )
                    }
                    _syncProgress.value = number + 1
                }
                if (found.isEmpty()) {
                    _message.value = "The radio returned no memories; the saved channels were kept"
                } else {
                    repository.replaceAll(SHARED_PROFILE_ID, found)
                    _message.value = "Read ${found.size} channels"
                }
            } finally {
                civController.returnToVfo()
                _syncProgress.value = null
            }
        }
    }

    fun exportJson(onReady: (String) -> Unit) {
        viewModelScope.launch { onReady(repository.exportJson(SHARED_PROFILE_ID)) }
    }

    fun importJson(text: String) {
        viewModelScope.launch {
            _message.value = try {
                "Imported ${repository.importJson(SHARED_PROFILE_ID, text)} channels"
            } catch (_: SerializationException) {
                "Import failed: this is not a valid channel list"
            } catch (_: IllegalArgumentException) {
                "Import failed: this is not a valid channel list"
            }
        }
    }

    fun tuneToChannel(ch: MemoryChannel) {
        val mode = RadioMode.entries.firstOrNull { it.name == ch.mode || it.label == ch.mode } ?: RadioMode.USB
        civController.setMode(mode, ch.filter)
        civController.setFrequency(ch.frequencyHz)
    }

    fun clearMessage() {
        _message.value = ""
    }
}
