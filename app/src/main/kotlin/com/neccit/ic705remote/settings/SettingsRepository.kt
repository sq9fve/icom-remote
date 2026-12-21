package com.neccit.ic705remote.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ic705_settings")

enum class AppTheme(val key: String, val label: String) {
    SYSTEM("system", "System"), LIGHT("light", "Light"), DARK("dark", "Dark")
}

enum class PttMode(val key: String, val label: String) {
    PUSH("push", "Hold"), TOGGLE("toggle", "Toggle"), HARDWARE("hardware", "Volume key")
}

data class AppSettings(
    val theme: AppTheme = AppTheme.DARK,
    val dynamicColor: Boolean = false,
    val keepScreenOn: Boolean = true,
    val pttMode: PttMode = PttMode.PUSH,
    val maxTxSeconds: Int = 180,
    val haptics: Boolean = true,
    val sampleRate: Int = 16000,
    val btRouting: Boolean = false,
    val jitterMs: Int = 60,
    val showWaterfall: Boolean = true,
) {
    companion object {
        val SAMPLE_RATES = listOf(8000, 16000, 24000, 48000)
        val MAX_TX_RANGE = 30..600
        val JITTER_RANGE = 20..300
    }
}

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val s = change(prefs.toSettings())
            prefs[THEME] = s.theme.key
            prefs[DYNAMIC_COLOR] = s.dynamicColor
            prefs[KEEP_SCREEN_ON] = s.keepScreenOn
            prefs[PTT_MODE] = s.pttMode.key
            prefs[MAX_TX_SECONDS] = s.maxTxSeconds
            prefs[HAPTICS] = s.haptics
            prefs[SAMPLE_RATE] = s.sampleRate
            prefs[BT_ROUTING] = s.btRouting
            prefs[JITTER_MS] = s.jitterMs
            prefs[SHOW_WATERFALL] = s.showWaterfall
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = AppTheme.entries.firstOrNull { it.key == this[THEME] } ?: d.theme,
            dynamicColor = this[DYNAMIC_COLOR] ?: d.dynamicColor,
            keepScreenOn = this[KEEP_SCREEN_ON] ?: d.keepScreenOn,
            pttMode = PttMode.entries.firstOrNull { it.key == this[PTT_MODE] } ?: d.pttMode,
            maxTxSeconds = (this[MAX_TX_SECONDS] ?: d.maxTxSeconds).coerceIn(AppSettings.MAX_TX_RANGE),
            haptics = this[HAPTICS] ?: d.haptics,
            sampleRate = this[SAMPLE_RATE]?.takeIf { it in AppSettings.SAMPLE_RATES } ?: d.sampleRate,
            btRouting = this[BT_ROUTING] ?: d.btRouting,
            jitterMs = (this[JITTER_MS] ?: d.jitterMs).coerceIn(AppSettings.JITTER_RANGE),
            showWaterfall = this[SHOW_WATERFALL] ?: d.showWaterfall,
        )
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val PTT_MODE = stringPreferencesKey("ptt_mode")
        val MAX_TX_SECONDS = intPreferencesKey("max_tx_seconds")
        val HAPTICS = booleanPreferencesKey("haptics")
        val SAMPLE_RATE = intPreferencesKey("audio_sample_rate")
        val BT_ROUTING = booleanPreferencesKey("bt_routing")
        val JITTER_MS = intPreferencesKey("jitter_ms")
        val SHOW_WATERFALL = booleanPreferencesKey("show_waterfall")
    }
}
