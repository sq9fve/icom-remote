package com.neccit.ic705remote.viewmodel

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ic705_settings")

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {

    companion object {
        val KEY_THEME = stringPreferencesKey("theme")                       // "system" | "light" | "dark"
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_PTT_MODE = stringPreferencesKey("ptt_mode")                 // "push" | "toggle" | "hardware"
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEY_AUDIO_SAMPLE_RATE = intPreferencesKey("audio_sample_rate")  // e.g. 16000 / 24000 / 48000
        val KEY_BT_ROUTING = booleanPreferencesKey("bt_routing")
        val KEY_JITTER_MS = intPreferencesKey("jitter_ms")                  // 20..300
        val KEY_MAX_TX_SECONDS = intPreferencesKey("max_tx_seconds")        // 30..600
        val KEY_HAPTICS = booleanPreferencesKey("haptics")
    }

    private val prefs = context.dataStore.data

    val theme: StateFlow<String> = prefs
        .map { it[KEY_THEME] ?: "system" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val dynamicColor: StateFlow<Boolean> = prefs
        .map { it[KEY_DYNAMIC_COLOR] ?: true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val pttMode: StateFlow<String> = prefs
        .map { it[KEY_PTT_MODE] ?: "push" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "push")

    val keepScreenOn: StateFlow<Boolean> = prefs
        .map { it[KEY_KEEP_SCREEN_ON] ?: true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val audioSampleRate: StateFlow<Int> = prefs
        .map { it[KEY_AUDIO_SAMPLE_RATE] ?: 16000 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 16000)

    val btRouting: StateFlow<Boolean> = prefs
        .map { it[KEY_BT_ROUTING] ?: false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val jitterMs: StateFlow<Int> = prefs
        .map { it[KEY_JITTER_MS] ?: 60 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 60)

    val maxTxSeconds: StateFlow<Int> = prefs
        .map { it[KEY_MAX_TX_SECONDS] ?: 180 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 180)

    val haptics: StateFlow<Boolean> = prefs
        .map { it[KEY_HAPTICS] ?: true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun updateTheme(value: String) {
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_THEME] = value }
        }
    }

    fun updateDynamicColor(value: Boolean) {
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_DYNAMIC_COLOR] = value }
        }
    }

    fun updatePttMode(value: String) {
        require(value in listOf("push", "toggle", "hardware")) {
            "PTT mode must be one of: push, toggle, hardware"
        }
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_PTT_MODE] = value }
        }
    }

    fun updateKeepScreenOn(value: Boolean) {
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_KEEP_SCREEN_ON] = value }
        }
    }

    fun updateAudioSampleRate(value: Int) {
        val valid = listOf(8000, 16000, 24000, 48000)
        require(value in valid) { "Sample rate must be one of: $valid" }
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_AUDIO_SAMPLE_RATE] = value }
        }
    }

    fun updateBtRouting(value: Boolean) {
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_BT_ROUTING] = value }
        }
    }

    fun updateJitterMs(value: Int) {
        val clamped = value.coerceIn(20, 300)
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_JITTER_MS] = clamped }
        }
    }

    fun updateMaxTxSeconds(value: Int) {
        val clamped = value.coerceIn(30, 600)
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_MAX_TX_SECONDS] = clamped }
        }
    }

    fun updateHaptics(value: Boolean) {
        viewModelScope.launch {
            context.dataStore.edit { it[KEY_HAPTICS] = value }
        }
    }
}
