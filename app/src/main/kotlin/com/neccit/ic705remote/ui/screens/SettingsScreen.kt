package com.neccit.ic705remote.ui.screens

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.settings.AppSettings
import com.neccit.ic705remote.settings.AppTheme
import com.neccit.ic705remote.settings.Palette
import com.neccit.ic705remote.settings.PttMode
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.theme.swatch
import com.neccit.ic705remote.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val s by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }, navigationIcon = { BackButton(onBack) }) },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState())) {
            Section("Display")
            PaletteSetting(s.palette) { v -> viewModel.update { it.copy(palette = v) } }
            if (!s.palette.alwaysDark) {
                ChoiceSetting("Brightness", AppTheme.entries, s.theme, { it.label }) { v -> viewModel.update { it.copy(theme = v) } }
            }
            SwitchSetting("Keep screen on", "While connected to a radio", s.keepScreenOn) { v ->
                viewModel.update { it.copy(keepScreenOn = v) }
            }

            HorizontalDivider()
            Section("Transmit")
            ChoiceSetting("PTT", PttMode.entries, s.pttMode, { it.label }) { v -> viewModel.update { it.copy(pttMode = v) } }
            SliderSetting("Maximum transmit time", s.maxTxSeconds, AppSettings.MAX_TX_RANGE, 30, "s") { v ->
                viewModel.update { it.copy(maxTxSeconds = v) }
            }
            SliderSetting("Microphone gain", s.micGainDb, AppSettings.MIC_GAIN_RANGE, 2, "dB") { v ->
                viewModel.update { it.copy(micGainDb = v) }
            }
            Text(
                "Adjusts this device's microphone, separately from the MIC level in the radio. " +
                    "Speak normally while transmitting and keep the MIC bar out of the red.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SwitchSetting("Vibrate on PTT", null, s.haptics) { v -> viewModel.update { it.copy(haptics = v) } }

            HorizontalDivider()
            Section("Audio")
            Text(
                "Changes apply from the next connection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            ChoiceSetting("Sample rate", AppSettings.SAMPLE_RATES, s.sampleRate, { "${it / 1000} kHz" }) { v ->
                viewModel.update { it.copy(sampleRate = v) }
            }
            SliderSetting("Jitter buffer", s.jitterMs, AppSettings.JITTER_RANGE, 20, "ms") { v ->
                viewModel.update { it.copy(jitterMs = v) }
            }
            SwitchSetting("Bluetooth headset", "Use its microphone and speaker when connected", s.btRouting) { v ->
                viewModel.update { it.copy(btRouting = v) }
            }

            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Diagnostics") },
                supportingContent = { Text("Share device and settings details") },
                trailingContent = {
                    TextButton(onClick = {
                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, diagnostics(s))
                        context.startActivity(Intent.createChooser(share, "Share diagnostics"))
                    }) { Text("Share") }
                },
            )
        }
    }
}

private fun diagnostics(s: AppSettings) = """
    IC-705 Remote diagnostics
    Android SDK: ${Build.VERSION.SDK_INT}
    Device: ${Build.MANUFACTURER} ${Build.MODEL}
    PTT: ${s.pttMode.key}, max ${s.maxTxSeconds} s
    Audio: ${s.sampleRate} Hz, jitter ${s.jitterMs} ms, Bluetooth ${s.btRouting}
""".trimIndent()

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
)

@Composable
private fun SwitchSetting(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = description?.let { { Text(it) } },
    trailingContent = { Switch(checked, onCheckedChange = null) },
    modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteSetting(selected: Palette, onSelect: (Palette) -> Unit) = ListItem(
    headlineContent = { Text("Colors") },
    supportingContent = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Palette.entries
                .filter { it != Palette.WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
                .forEach { p ->
                    FilterChip(
                        selected = p == selected,
                        onClick = { onSelect(p) },
                        label = { Text(p.label) },
                        leadingIcon = if (p == Palette.WALLPAPER) null else {
                            { Box(Modifier.size(14.dp).background(p.swatch, CircleShape)) }
                        },
                    )
                }
        }
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceSetting(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(selected = it == selected, onClick = { onSelect(it) }, label = { Text(label(it)) }) }
        }
    },
)

/** Saves when the drag ends rather than on every movement. */
@Composable
private fun SliderSetting(title: String, value: Int, range: IntRange, step: Int, unit: String, onChange: (Int) -> Unit) {
    var dragged by remember(value) { mutableFloatStateOf(value.toFloat()) }
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Text("${dragged.roundToInt()} $unit", style = MaterialTheme.typography.bodyMedium) },
        supportingContent = {
            Slider(
                value = dragged,
                onValueChange = { dragged = it },
                onValueChangeFinished = { onChange(dragged.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = (range.last - range.first) / step - 1,
                modifier = Modifier.semantics { contentDescription = title },
            )
        },
    )
}
