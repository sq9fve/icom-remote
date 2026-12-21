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

/** Colour sets. [alwaysDark] ones make no sense on a light background and ignore [AppTheme]. */
enum class Palette(val key: String, val label: String, val alwaysDark: Boolean = false) {
    GREEN("green", "Green"),
    HACKER("hacker", "Hacker", alwaysDark = true),
    GRAPHITE("graphite", "Graphite", alwaysDark = true),
    ICOM("icom", "Radio blue"),
    AMBER("amber", "Amber"),
    CYBER("cyber", "Cyber"),
    NIGHT_RED("night_red", "Night red", alwaysDark = true),
    WALLPAPER("wallpaper", "Wallpaper"), // Material You, Android 12+
}

enum class PttMode(val key: String, val label: String) {
    PUSH("push", "Hold"), TOGGLE("toggle", "Toggle"), HARDWARE("hardware", "Volume key")
}

data class AppSettings(
    val theme: AppTheme = AppTheme.DARK,
    val palette: Palette = Palette.GREEN,
    val keepScreenOn: Boolean = true,
    val pttMode: PttMode = PttMode.PUSH,
    val maxTxSeconds: Int = 180,
    val haptics: Boolean = true,
    val micGainDb: Int = 0,
    val sampleRate: Int = 16000,
    val btRouting: Boolean = false,
    val jitterMs: Int = 60,
    /** Which tab was open last on the control screen: waterfall or levels. */
    val showWaterfall: Boolean = true,
) {
    companion object {
        val SAMPLE_RATES = listOf(8000, 16000, 24000, 48000)
        val MAX_TX_RANGE = 30..600
        val JITTER_RANGE = 20..300
        val MIC_GAIN_RANGE = -20..20
    }
}

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val s = change(prefs.toSettings())
            prefs[THEME] = s.theme.key
            prefs[PALETTE] = s.palette.key
            prefs[KEEP_SCREEN_ON] = s.keepScreenOn
            prefs[PTT_MODE] = s.pttMode.key
            prefs[MAX_TX_SECONDS] = s.maxTxSeconds
            prefs[HAPTICS] = s.haptics
            prefs[MIC_GAIN_DB] = s.micGainDb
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
            palette = Palette.entries.firstOrNull { it.key == this[PALETTE] }
                ?: if (this[OLD_DYNAMIC_COLOR] == true) Palette.WALLPAPER else d.palette,
            keepScreenOn = this[KEEP_SCREEN_ON] ?: d.keepScreenOn,
            pttMode = PttMode.entries.firstOrNull { it.key == this[PTT_MODE] } ?: d.pttMode,
            maxTxSeconds = (this[MAX_TX_SECONDS] ?: d.maxTxSeconds).coerceIn(AppSettings.MAX_TX_RANGE),
            haptics = this[HAPTICS] ?: d.haptics,
            micGainDb = (this[MIC_GAIN_DB] ?: d.micGainDb).coerceIn(AppSettings.MIC_GAIN_RANGE),
            sampleRate = this[SAMPLE_RATE]?.takeIf { it in AppSettings.SAMPLE_RATES } ?: d.sampleRate,
            btRouting = this[BT_ROUTING] ?: d.btRouting,
            jitterMs = (this[JITTER_MS] ?: d.jitterMs).coerceIn(AppSettings.JITTER_RANGE),
            showWaterfall = this[SHOW_WATERFALL] ?: d.showWaterfall,
        )
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val PALETTE = stringPreferencesKey("palette")
        val OLD_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color") // replaced by PALETTE
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val PTT_MODE = stringPreferencesKey("ptt_mode")
        val MAX_TX_SECONDS = intPreferencesKey("max_tx_seconds")
        val HAPTICS = booleanPreferencesKey("haptics")
        val MIC_GAIN_DB = intPreferencesKey("mic_gain_db")
        val SAMPLE_RATE = intPreferencesKey("audio_sample_rate")
        val BT_ROUTING = booleanPreferencesKey("bt_routing")
        val JITTER_MS = intPreferencesKey("jitter_ms")
        val SHOW_WATERFALL = booleanPreferencesKey("show_waterfall")
    }
}
