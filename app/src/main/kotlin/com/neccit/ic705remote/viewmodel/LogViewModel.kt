package com.neccit.ic705remote.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.data.db.entity.QsoLog
import com.neccit.ic705remote.data.repository.QsoLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** Not finished yet. Stored in the database, so an open QSO survives leaving the screen. */
val QsoLog.isOpen: Boolean get() = endTimeMs == 0L

@HiltViewModel
class LogViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: QsoLogRepository,
    private val civController: CivController,
) : ViewModel() {

    /** Newest first; null until loaded. */
    val logs: StateFlow<List<QsoLog>?> = repository.getAllLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    /** Opens a QSO on the radio's current frequency and mode. */
    fun startQso() {
        val radio = civController.radioState.value
        val report = if (radio.mode.name.startsWith("CW") || radio.mode.name.startsWith("RTTY")) "599" else "59"
        viewModelScope.launch {
            repository.insert(
                QsoLog(
                    startTimeMs = System.currentTimeMillis(),
                    frequencyHz = radio.frequencyHz,
                    mode = radio.mode.name,
                    rstSent = report,
                    rstReceived = report,
                )
            )
        }
    }

    /** Saves edits; an open QSO is closed at the current time. */
    fun saveQso(log: QsoLog) {
        viewModelScope.launch {
            repository.update(if (log.isOpen) log.copy(endTimeMs = System.currentTimeMillis()) else log)
        }
    }

    fun deleteLog(log: QsoLog) {
        viewModelScope.launch { repository.delete(log) }
    }

    fun exportAdif(target: Uri) {
        viewModelScope.launch {
            _message.value = try {
                val adif = repository.exportAdif()
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(target, "wt")
                        ?: throw IOException("file is not writable")
                    out.use { it.write(adif.toByteArray()) }
                }
                "Log exported"
            } catch (e: IOException) {
                "Export failed: ${e.message}"
            }
        }
    }

    fun clearMessage() {
        _message.value = ""
    }
}
