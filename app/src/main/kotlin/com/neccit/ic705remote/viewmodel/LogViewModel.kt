package com.neccit.ic705remote.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.data.db.entity.QsoLog
import com.neccit.ic705remote.data.repository.QsoLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LogViewModel @Inject constructor(
    private val qsoLogRepository: QsoLogRepository,
) : ViewModel() {

    val logs: StateFlow<List<QsoLog>> = qsoLogRepository.getAllLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeQsoId = MutableStateFlow<Long?>(null)
    val activeQsoId: StateFlow<Long?> = _activeQsoId.asStateFlow()

    private val _adifExport = MutableStateFlow("")
    val adifExport: StateFlow<String> = _adifExport.asStateFlow()

    private val _errorMessage = MutableStateFlow("")
    val errorMessage: StateFlow<String> = _errorMessage.asStateFlow()

    /**
     * Creates a new QSO log entry with the given frequency and mode, stamped at the current time.
     * The returned ID is stored in [activeQsoId] so the UI can finish the QSO later.
     */
    fun startQso(freqHz: Long, mode: String, profileId: Long) {
        viewModelScope.launch {
            val log = QsoLog(
                startTimeMs = System.currentTimeMillis(),
                frequencyHz = freqHz,
                mode = mode,
                profileId = profileId,
            )
            val id = qsoLogRepository.insert(log)
            _activeQsoId.value = id
        }
    }

    /**
     * Completes the active or any specified QSO with contact details.
     */
    fun finishQso(
        id: Long,
        callsign: String,
        rstSent: String,
        rstRcvd: String,
        name: String,
        grid: String,
        comment: String,
    ) {
        viewModelScope.launch {
            val existing = logs.value.firstOrNull { it.id == id } ?: return@launch
            val finished = existing.copy(
                endTimeMs = System.currentTimeMillis(),
                callsign = callsign.trim().uppercase(),
                rstSent = rstSent.trim().ifEmpty { "59" },
                rstReceived = rstRcvd.trim().ifEmpty { "59" },
                operatorName = name.trim(),
                grid = grid.trim().uppercase(),
                comment = comment.trim(),
            )
            qsoLogRepository.update(finished)
            if (_activeQsoId.value == id) {
                _activeQsoId.value = null
            }
        }
    }

    fun deleteLog(log: QsoLog) {
        viewModelScope.launch {
            qsoLogRepository.delete(log)
            if (_activeQsoId.value == log.id) {
                _activeQsoId.value = null
            }
        }
    }

    /**
     * Generates an ADIF-formatted string of all QSO logs and stores it in [adifExport].
     * The caller may then share the string via the system share sheet.
     */
    fun exportAdif(onReady: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val adif = qsoLogRepository.exportAdif()
                _adifExport.value = adif
                onReady(adif)
            } catch (e: Exception) {
                _errorMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun clearError() {
        _errorMessage.value = ""
    }
}
