package com.neccit.ic705remote.ui.screens

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current

    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val pttMode by viewModel.pttMode.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val audioSampleRate by viewModel.audioSampleRate.collectAsStateWithLifecycle()
    val btRouting by viewModel.btRouting.collectAsStateWithLifecycle()
    val jitterMs by viewModel.jitterMs.collectAsStateWithLifecycle()
    val maxTxSeconds by viewModel.maxTxSeconds.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Navigate back" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // ---- UI Section ----
            SectionHeader("UI")

            // Theme
            var themeMenuExpanded by remember { mutableStateOf(false) }
            val themeOptions = listOf("system" to "System Default", "light" to "Light", "dark" to "Dark")
            ListItem(
                headlineContent = { Text("Theme") },
                supportingContent = { Text(themeOptions.firstOrNull { it.first == theme }?.second ?: theme) },
                trailingContent = {
                    ExposedDropdownMenuBox(
                        expanded = themeMenuExpanded,
                        onExpandedChange = { themeMenuExpanded = it },
                        modifier = Modifier.width(160.dp)
                    ) {
                        OutlinedTextField(
                            value = themeOptions.firstOrNull { it.first == theme }?.second ?: theme,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = themeMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .width(160.dp)
                                .semantics { contentDescription = "Theme selector: current is $theme" }
                        )
                        ExposedDropdownMenu(
                            expanded = themeMenuExpanded,
                            onDismissRequest = { themeMenuExpanded = false }
                        ) {
                            themeOptions.forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        viewModel.updateTheme(value)
                                        themeMenuExpanded = false
                                    },
                                    modifier = Modifier.semantics { contentDescription = "Select $label theme" }
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Theme setting" }
            )

            // Dynamic color (Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text("Dynamic Color") },
                    supportingContent = { Text("Use wallpaper-based colors (Material You)") },
                    trailingContent = {
                        Switch(
                            checked = dynamicColor,
                            onCheckedChange = { viewModel.updateDynamicColor(it) },
                            modifier = Modifier.semantics { contentDescription = "Dynamic color toggle" }
                        )
                    },
                    modifier = Modifier.semantics { contentDescription = "Dynamic color setting" }
                )
            }

            // Keep Screen On
            ListItem(
                headlineContent = { Text("Keep Screen On") },
                supportingContent = { Text("Prevent screen from sleeping during a session") },
                trailingContent = {
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = { viewModel.updateKeepScreenOn(it) },
                        modifier = Modifier.semantics { contentDescription = "Keep screen on toggle" }
                    )
                },
                modifier = Modifier.semantics { contentDescription = "Keep screen on setting" }
            )

            HorizontalDivider()

            // ---- PTT Section ----
            SectionHeader("PTT")

            var pttMenuExpanded by remember { mutableStateOf(false) }
            val pttOptions = listOf(
                "push" to "Push-and-Hold",
                "toggle" to "Toggle",
                "hardware" to "Hardware Button"
            )
            ListItem(
                headlineContent = { Text("PTT Mode") },
                supportingContent = { Text(pttOptions.firstOrNull { it.first == pttMode }?.second ?: pttMode) },
                trailingContent = {
                    ExposedDropdownMenuBox(
                        expanded = pttMenuExpanded,
                        onExpandedChange = { pttMenuExpanded = it },
                        modifier = Modifier.width(180.dp)
                    ) {
                        OutlinedTextField(
                            value = pttOptions.firstOrNull { it.first == pttMode }?.second ?: pttMode,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = pttMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .width(180.dp)
                                .semantics { contentDescription = "PTT mode selector: current is $pttMode" }
                        )
                        ExposedDropdownMenu(
                            expanded = pttMenuExpanded,
                            onDismissRequest = { pttMenuExpanded = false }
                        ) {
                            pttOptions.forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        viewModel.updatePttMode(value)
                                        pttMenuExpanded = false
                                    },
                                    modifier = Modifier.semantics { contentDescription = "Select $label PTT mode" }
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.semantics { contentDescription = "PTT mode setting" }
            )

            ListItem(
                headlineContent = { Text("Max TX Time") },
                supportingContent = {
                    Column {
                        Text("Auto-release PTT after $maxTxSeconds seconds")
                        Slider(
                            value = maxTxSeconds.toFloat(),
                            onValueChange = { viewModel.updateMaxTxSeconds(it.toInt()) },
                            valueRange = 30f..600f,
                            steps = 19,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Max TX seconds slider: $maxTxSeconds seconds" }
                        )
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Maximum transmit time setting" }
            )

            ListItem(
                headlineContent = { Text("Haptic Feedback") },
                supportingContent = { Text("Vibrate on PTT press and release") },
                trailingContent = {
                    Switch(
                        checked = haptics,
                        onCheckedChange = { viewModel.updateHaptics(it) },
                        modifier = Modifier.semantics { contentDescription = "Haptic feedback toggle" }
                    )
                },
                modifier = Modifier.semantics { contentDescription = "Haptic feedback setting" }
            )

            HorizontalDivider()

            // ---- Audio Section ----
            SectionHeader("Audio")

            var sampleRateMenuExpanded by remember { mutableStateOf(false) }
            val sampleRateOptions = listOf(8000, 16000, 24000, 48000)
            ListItem(
                headlineContent = { Text("Sample Rate") },
                supportingContent = { Text("$audioSampleRate Hz — lower = less bandwidth, higher = better quality") },
                trailingContent = {
                    ExposedDropdownMenuBox(
                        expanded = sampleRateMenuExpanded,
                        onExpandedChange = { sampleRateMenuExpanded = it },
                        modifier = Modifier.width(130.dp)
                    ) {
                        OutlinedTextField(
                            value = "${audioSampleRate / 1000}k",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sampleRateMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .width(130.dp)
                                .semantics { contentDescription = "Sample rate selector: $audioSampleRate Hz" }
                        )
                        ExposedDropdownMenu(
                            expanded = sampleRateMenuExpanded,
                            onDismissRequest = { sampleRateMenuExpanded = false }
                        ) {
                            sampleRateOptions.forEach { rate ->
                                DropdownMenuItem(
                                    text = { Text("${rate / 1000} kHz") },
                                    onClick = {
                                        viewModel.updateAudioSampleRate(rate)
                                        sampleRateMenuExpanded = false
                                    },
                                    modifier = Modifier.semantics { contentDescription = "Select ${rate / 1000} kHz sample rate" }
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Audio sample rate setting" }
            )

            ListItem(
                headlineContent = { Text("Bluetooth Audio Routing") },
                supportingContent = { Text("Route audio through Bluetooth headset when connected") },
                trailingContent = {
                    Switch(
                        checked = btRouting,
                        onCheckedChange = { viewModel.updateBtRouting(it) },
                        modifier = Modifier.semantics { contentDescription = "Bluetooth routing toggle" }
                    )
                },
                modifier = Modifier.semantics { contentDescription = "Bluetooth audio routing setting" }
            )

            ListItem(
                headlineContent = { Text("Jitter Buffer") },
                supportingContent = {
                    Column {
                        Text("Target delay: $jitterMs ms — increase for poor networks")
                        Slider(
                            value = jitterMs.toFloat(),
                            onValueChange = { viewModel.updateJitterMs(it.toInt()) },
                            valueRange = 20f..300f,
                            steps = 27,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Jitter buffer slider: $jitterMs milliseconds" }
                        )
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Jitter buffer setting" }
            )

            HorizontalDivider()

            // ---- Network Section ----
            SectionHeader("Network")

            ListItem(
                headlineContent = { Text("Discovery Port") },
                supportingContent = { Text("UDP port 50001 (RS-BA1 default, not configurable)") },
                modifier = Modifier.semantics { contentDescription = "Network discovery port information" }
            )

            HorizontalDivider()

            // ---- Advanced Section ----
            SectionHeader("Advanced")

            ListItem(
                headlineContent = { Text("Protocol Log") },
                supportingContent = { Text("View raw CI-V frame traffic for debugging") },
                trailingContent = {
                    TextButton(
                        onClick = { /* Protocol log viewer screen - placeholder */ },
                        modifier = Modifier.semantics { contentDescription = "Open protocol log viewer" }
                    ) { Text("View") }
                },
                modifier = Modifier.semantics { contentDescription = "Protocol log viewer" }
            )

            ListItem(
                headlineContent = { Text("Export Diagnostic Bundle") },
                supportingContent = { Text("Share logs and session info for support") },
                trailingContent = {
                    TextButton(
                        onClick = {
                            val diagnosticText = buildString {
                                appendLine("=== IC-705 Remote Diagnostic Bundle ===")
                                appendLine("Generated: ${java.util.Date()}")
                                appendLine("Android SDK: ${Build.VERSION.SDK_INT}")
                                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                                appendLine()
                                appendLine("Settings snapshot:")
                                appendLine("  Theme: currently stored in DataStore")
                                appendLine("  PTT Mode: $pttMode")
                                appendLine("  Sample Rate: $audioSampleRate Hz")
                                appendLine("  Jitter Buffer: $jitterMs ms")
                                appendLine("  Max TX: $maxTxSeconds s")
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, diagnosticText)
                                putExtra(Intent.EXTRA_SUBJECT, "IC-705 Remote Diagnostics")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export Diagnostics"))
                        },
                        modifier = Modifier.semantics { contentDescription = "Export diagnostic bundle" }
                    ) { Text("Share") }
                },
                modifier = Modifier.semantics { contentDescription = "Export diagnostic bundle" }
            )

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}
