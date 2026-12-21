package com.neccit.ic705remote.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.civ.commands.toSMeterString
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.service.RadioService
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BandEntry(val label: String, val mhz: Int)

private val BANDS = listOf(
    BandEntry("160m", 1),
    BandEntry("80m", 3),
    BandEntry("60m", 5),
    BandEntry("40m", 7),
    BandEntry("30m", 10),
    BandEntry("20m", 14),
    BandEntry("17m", 18),
    BandEntry("15m", 21),
    BandEntry("12m", 24),
    BandEntry("10m", 28),
    BandEntry("6m", 50),
    BandEntry("2m", 144),
    BandEntry("70cm", 430),
)

private val TUNING_STEPS = listOf(10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L)
private val TUNING_STEP_LABELS = listOf("10 Hz", "100 Hz", "1 kHz", "10 kHz", "100 kHz", "1 MHz")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainControlScreen(
    onNavigateSpectrum: () -> Unit,
    onNavigateMemory: () -> Unit,
    onNavigateLog: () -> Unit,
    onNavigateSettings: () -> Unit,
    onDisconnected: () -> Unit,
    viewModel: MainControlViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val txVuDb by viewModel.txVuDb.collectAsStateWithLifecycle()
    val rxVuDb by viewModel.rxVuDb.collectAsStateWithLifecycle()

    var radioService by remember { mutableStateOf<RadioService?>(null) }
    val serviceConnection = remember {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                radioService = (binder as? RadioService.RadioBinder)?.service
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                radioService = null
            }
        }
    }
    DisposableEffect(Unit) {
        val intent = Intent(context, RadioService::class.java)
        context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        onDispose { context.unbindService(serviceConnection) }
    }

    var recordPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val recordPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> recordPermissionGranted = granted }
    LaunchedEffect(Unit) {
        if (!recordPermissionGranted) recordPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Guard: only navigate back after we've seen a connected state.
    // Without this, the stateIn initial value (Idle) fires onDisconnected immediately on first composition.
    var hasBeenConnected by remember { mutableStateOf(false) }
    if (sessionState is SessionState.Streaming || sessionState is SessionState.Connected) {
        hasBeenConnected = true
    }
    LaunchedEffect(sessionState) {
        if (hasBeenConnected && (sessionState is SessionState.Idle || sessionState is SessionState.Error)) {
            onDisconnected()
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var tuningStepIndex by remember { mutableIntStateOf(2) } // default 1 kHz
    val tuningStep by remember { derivedStateOf { TUNING_STEPS[tuningStepIndex] } }
    var showFreqDialog by remember { mutableStateOf(false) }

    val vibrator = remember { context.getSystemService(Vibrator::class.java) }

    val connected = sessionState is SessionState.Streaming || sessionState is SessionState.Connected
    val connDotColor = if (connected) Color(0xFF4CAF50) else Color(0xFFF44336)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ICOM Remote")
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(connDotColor, CircleShape)
                                .semantics { contentDescription = if (connected) "Connected" else "Disconnected" }
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.semantics { contentDescription = "Open navigation menu" }
                        ) {
                            Icon(Icons.Default.Menu, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Spectrum") },
                                onClick = { menuExpanded = false; onNavigateSpectrum() }
                            )
                            DropdownMenuItem(
                                text = { Text("Memory") },
                                onClick = { menuExpanded = false; onNavigateMemory() }
                            )
                            DropdownMenuItem(
                                text = { Text("Log") },
                                onClick = { menuExpanded = false; onNavigateLog() }
                            )
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                onClick = { menuExpanded = false; onNavigateSettings() }
                            )
                            DropdownMenuItem(
                                text = { Text("Disconnect", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuExpanded = false
                                    radioService?.let { viewModel.setPtt(false, it) }
                                    radioService?.let { svc ->
                                        val intent = Intent(context, RadioService::class.java)
                                            .apply { action = RadioService.ACTION_DISCONNECT }
                                        context.startService(intent)
                                    }
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // CARD 1: Frequency Display
            item {
                FrequencyCard(
                    radioState = radioState,
                    tuningStep = tuningStep,
                    tuningStepIndex = tuningStepIndex,
                    onStepChange = { tuningStepIndex = it },
                    onFrequencyChange = { hz ->
                        viewModel.setFrequency(hz)
                        viewModel.rememberFrequencyForBand(hz)
                    },
                    onLongPress = { showFreqDialog = true },
                )
            }

            // CARD 2: Band Buttons
            item {
                BandCard(
                    currentFreqHz = radioState.frequencyHz,
                    onBandSelect = { mhz ->
                        viewModel.setFrequencyByBand(mhz)
                    }
                )
            }

            // CARD 3: Mode + Filter + VFO
            item {
                ModeFilterCard(
                    radioState = radioState,
                    onModeChange = { mode -> viewModel.setMode(mode, radioState.filter) },
                    onFilterChange = { filter -> viewModel.setMode(radioState.mode, filter) },
                    onDataMode = { viewModel.setDataMode(it) },
                    onVfoA = { viewModel.selectVfo(0) },
                    onVfoB = { viewModel.selectVfo(1) },
                    onVfoEqual = { viewModel.equalizeVfo() },
                    onVfoSwap = { viewModel.swapVfo() },
                    onSplit = { viewModel.setSplit(!radioState.splitOn) },
                )
            }

            // CARD 4: Meters
            item {
                MetersCard(radioState = radioState)
            }

            // CARD 5: Quick Controls
            item {
                QuickControlsCard(
                    radioState = radioState,
                    onAfGain = { viewModel.setAfGain(it) },
                    onRfGain = { viewModel.setRfGain(it) },
                    onSql = { viewModel.setSql(it) },
                    onMicGain = { viewModel.setMicGain(it) },
                    onRfPower = { viewModel.setRfPower(it) },
                    onComp = { viewModel.setCompLevel(it) },
                    onNr = { viewModel.setNr(it) },
                    onNb = { viewModel.setNb(it) },
                    onNotch = { viewModel.setNotch(it) },
                    onCompToggle = { viewModel.setComp(it) },
                    onVox = { viewModel.setVox(it) },
                    onMonitor = { viewModel.setMonitor(it) },
                    onBkIn = { viewModel.setBkIn(it) },
                    onAgc = { viewModel.setAgc(it) },
                )
            }

            // PTT + VU + Tuner row
            item {
                PttVuTunerRow(
                    radioState = radioState,
                    txVuDb = txVuDb,
                    rxVuDb = rxVuDb,
                    onPttDown = {
                        radioService?.let { viewModel.setPtt(true, it) }
                        vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
                    },
                    onPttUp = {
                        radioService?.let { viewModel.setPtt(false, it) }
                        vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
                    },
                    onTune = { viewModel.startTuner() },
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showFreqDialog) {
        FrequencyInputDialog(
            currentHz = radioState.frequencyHz,
            onDismiss = { showFreqDialog = false },
            onConfirm = { hz ->
                viewModel.setFrequency(hz)
                viewModel.rememberFrequencyForBand(hz)
                showFreqDialog = false
            }
        )
    }
}

@Composable
private fun FrequencyCard(
    radioState: RadioState,
    tuningStep: Long,
    tuningStepIndex: Int,
    onStepChange: (Int) -> Unit,
    onFrequencyChange: (Long) -> Unit,
    onLongPress: () -> Unit,
) {
    val hz = radioState.frequencyHz
    val mhzPart = hz / 1_000_000L
    val khzPart = (hz % 1_000_000L) / 1_000L
    val hzPart = hz % 1_000L

    val freqString = "%2d.%03d.%03d".format(mhzPart, khzPart, hzPart)

    // Track horizontal drag for tuning step change
    var dragAccumX by remember { mutableFloatStateOf(0f) }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(tuningStep) {
                            detectDragGestures(
                                onDragStart = { dragAccumX = 0f },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val steps = (-dragAmount.y / 8f).toLong()
                                    if (steps != 0L) {
                                        onFrequencyChange((hz + steps * tuningStep).coerceAtLeast(100_000L))
                                    }
                                    dragAccumX += dragAmount.x
                                    if (dragAccumX > 80f) {
                                        dragAccumX = 0f
                                        onStepChange((tuningStepIndex - 1).coerceAtLeast(0))
                                    } else if (dragAccumX < -80f) {
                                        dragAccumX = 0f
                                        onStepChange((tuningStepIndex + 1).coerceAtMost(TUNING_STEPS.size - 1))
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = { onLongPress() })
                        }
                        .semantics {
                            contentDescription = "Frequency display: ${hz / 1_000.0} kHz. Drag vertically to tune, horizontally to change step, long-press to enter frequency."
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "%2d".format(mhzPart),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = ".",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Text(
                            text = "%03d".format(khzPart),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = ".",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 30.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                        Text(
                            text = "%03d".format(hzPart),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 30.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Hz",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                DialKnob(
                    onSteps = { steps ->
                        onFrequencyChange((hz + steps * tuningStep).coerceAtLeast(100_000L))
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "Step: ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TUNING_STEP_LABELS.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = idx == tuningStepIndex,
                        onClick = { onStepChange(idx) },
                        label = { Text(label, fontSize = 10.sp) },
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .height(28.dp)
                            .semantics { contentDescription = "Tuning step $label" }
                    )
                }
            }
        }
    }
}

@Composable
private fun BandCard(
    currentFreqHz: Long,
    onBandSelect: (Int) -> Unit,
) {
    val currentBandMhz = (currentFreqHz / 1_000_000L).toInt()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(
                "Band",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BANDS.forEach { band ->
                    val isCurrent = band.mhz == currentBandMhz ||
                        (band.mhz == 1 && currentBandMhz in 1..3 && currentFreqHz < 3_000_000L) ||
                        (band.mhz == 3 && currentFreqHz in 3_500_000L..4_000_000L) ||
                        (band.mhz == 5 && currentFreqHz in 5_000_000L..6_000_000L) ||
                        (band.mhz == 7 && currentFreqHz in 7_000_000L..7_300_000L)
                    FilterChip(
                        selected = isCurrent,
                        onClick = { onBandSelect(band.mhz) },
                        label = { Text(band.label) },
                        modifier = Modifier.semantics { contentDescription = "Switch to ${band.label} band" }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeFilterCard(
    radioState: RadioState,
    onModeChange: (RadioMode) -> Unit,
    onFilterChange: (Int) -> Unit,
    onDataMode: (Boolean) -> Unit,
    onVfoA: () -> Unit,
    onVfoB: () -> Unit,
    onVfoEqual: () -> Unit,
    onVfoSwap: () -> Unit,
    onSplit: () -> Unit,
) {
    val modes = RadioMode.entries
    val chipPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            // Mode row
            Text(
                "Mode",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                modes.forEach { mode ->
                    FilterChip(
                        selected = radioState.mode == mode,
                        onClick = { onModeChange(mode) },
                        label = { Text(mode.name.replace("_", "-")) },
                        modifier = Modifier.semantics { contentDescription = "Select mode ${mode.name}" }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            // Filter + VFO row (filter left, VFO right-aligned)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Filter chips + DATA toggle
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(1, 2, 3).forEach { f ->
                        FilterChip(
                            selected = radioState.filter == f,
                            onClick = { onFilterChange(f) },
                            label = { Text("FIL$f") },
                            modifier = Modifier
                                .height(32.dp)
                                .semantics { contentDescription = "Select filter $f" }
                        )
                    }
                    FilterChip(
                        selected = radioState.dataMode,
                        onClick = { onDataMode(!radioState.dataMode) },
                        label = { Text("DATA") },
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Toggle digital data mode" }
                    )
                }
                // VFO controls right-aligned
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = radioState.activeVfo == 0,
                        onClick = onVfoA,
                        label = { Text("A") },
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Select VFO A" }
                    )
                    FilterChip(
                        selected = radioState.activeVfo == 1,
                        onClick = onVfoB,
                        label = { Text("B") },
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Select VFO B" }
                    )
                    Button(
                        onClick = onVfoEqual,
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Copy VFO A to VFO B" },
                        contentPadding = chipPadding,
                    ) { Text("A=B", fontSize = 11.sp) }
                    Button(
                        onClick = onVfoSwap,
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Swap VFO A and B" },
                        contentPadding = chipPadding,
                    ) { Text("A↔B", fontSize = 11.sp) }
                    FilterChip(
                        selected = radioState.splitOn,
                        onClick = onSplit,
                        label = { Text("SPL") },
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "Toggle split operation" }
                    )
                }
            }
        }
    }
}

private const val S_METER_MAX = 288f  // 0x0120 = S9+60dB

@Composable
private fun MetersCard(radioState: RadioState) {
    val sMeterNorm = (radioState.sMeter / S_METER_MAX).coerceIn(0f, 1f)
    val sMeterAnim by animateFloatAsState(
        targetValue = sMeterNorm,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "smeter"
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("S-Meter", style = MaterialTheme.typography.labelMedium)
                Text(
                    radioState.sMeter.toSMeterString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            // S-meter bar with labels
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .semantics { contentDescription = "S-meter: ${(sMeterNorm * 9).toInt() + 1} S-units" }
            ) {
                LinearProgressIndicator(
                    progress = { sMeterAnim },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .align(Alignment.CenterStart),
                    color = when {
                        sMeterNorm > 0.85f -> Color(0xFFF44336)
                        sMeterNorm > 0.65f -> Color(0xFFFF9800)
                        else -> Color(0xFF4CAF50)
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("S1", "S3", "S5", "S7", "S9", "+20", "+40", "+60").forEach { label ->
                    Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                }
            }
            // TX meters always visible — avoids layout shift when PTT is pressed
            Spacer(Modifier.height(8.dp))
            Text("TX Meters", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TxMeterBar("PWR", radioState.pwrMeter / 255f, Modifier.weight(1f))
                TxMeterBar("SWR", radioState.swrMeter / 255f, Modifier.weight(1f))
                TxMeterBar("ALC", radioState.alcMeter / 255f, Modifier.weight(1f))
                TxMeterBar("COMP", radioState.compMeter / 255f, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TxMeterBar(label: String, value: Float, modifier: Modifier = Modifier) {
    val anim by animateFloatAsState(
        targetValue = value.coerceIn(0f, 1f),
        animationSpec = tween(100),
        label = label
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LinearProgressIndicator(
            progress = { anim },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .semantics { contentDescription = "$label meter: ${(anim * 100).toInt()}%" },
            color = if (value > 0.8f) Color(0xFFF44336) else MaterialTheme.colorScheme.primary,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickControlsCard(
    radioState: RadioState,
    onAfGain: (Int) -> Unit,
    onRfGain: (Int) -> Unit,
    onSql: (Int) -> Unit,
    onMicGain: (Int) -> Unit,
    onRfPower: (Int) -> Unit,
    onComp: (Int) -> Unit,
    onNr: (Boolean) -> Unit,
    onNb: (Boolean) -> Unit,
    onNotch: (Boolean) -> Unit,
    onCompToggle: (Boolean) -> Unit,
    onVox: (Boolean) -> Unit,
    onMonitor: (Boolean) -> Unit,
    onBkIn: (Boolean) -> Unit,
    onAgc: (Int) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Controls", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))

            // Sliders
            listOf(
                Triple("AF", radioState.afGain, onAfGain),
                Triple("RF", radioState.rfGain, onRfGain),
                Triple("SQL", radioState.squelch, onSql),
                Triple("MIC", radioState.micGain, onMicGain),
                Triple("PWR", radioState.rfPower, onRfPower),
                Triple("COMP", radioState.compLevel, onComp),
            ).forEach { (label, value, onChange) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(40.dp)
                    )
                    Slider(
                        value = value / 255f,
                        onValueChange = { onChange((it * 255).toInt()) },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "$label slider: $value" }
                    )
                    Text(
                        "${(value * 100 / 255)}%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(36.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Toggle buttons
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Preamp
                listOf(0, 1, 2).forEach { p ->
                    FilterChip(
                        selected = radioState.preamp == p,
                        onClick = { /* Preamp set via separate CI-V command – placeholder */ },
                        label = { Text(if (p == 0) "PRE OFF" else "PRE$p") },
                        modifier = Modifier.semantics { contentDescription = "Preamp level $p" }
                    )
                }
                FilterChip(
                    selected = radioState.attOn,
                    onClick = { /* ATT toggle */ },
                    label = { Text("ATT") },
                    modifier = Modifier.semantics { contentDescription = "Attenuator toggle" }
                )
                FilterChip(
                    selected = radioState.nbOn,
                    onClick = { onNb(!radioState.nbOn) },
                    label = { Text("NB") },
                    modifier = Modifier.semantics { contentDescription = "Noise blanker toggle" }
                )
                FilterChip(
                    selected = radioState.nrOn,
                    onClick = { onNr(!radioState.nrOn) },
                    label = { Text("NR") },
                    modifier = Modifier.semantics { contentDescription = "Noise reduction toggle" }
                )
                FilterChip(
                    selected = radioState.notchOn,
                    onClick = { onNotch(!radioState.notchOn) },
                    label = { Text("NOTCH") },
                    modifier = Modifier.semantics { contentDescription = "Notch filter toggle" }
                )
                FilterChip(
                    selected = radioState.compOn,
                    onClick = { onCompToggle(!radioState.compOn) },
                    label = { Text("COMP") },
                    modifier = Modifier.semantics { contentDescription = "Compressor toggle" }
                )
                FilterChip(
                    selected = radioState.voxOn,
                    onClick = { onVox(!radioState.voxOn) },
                    label = { Text("VOX") },
                    modifier = Modifier.semantics { contentDescription = "VOX toggle" }
                )
                FilterChip(
                    selected = radioState.monitorOn,
                    onClick = { onMonitor(!radioState.monitorOn) },
                    label = { Text("MON") },
                    modifier = Modifier.semantics { contentDescription = "Monitor toggle" }
                )
                FilterChip(
                    selected = radioState.bkInOn,
                    onClick = { onBkIn(!radioState.bkInOn) },
                    label = { Text("BK-IN") },
                    modifier = Modifier.semantics { contentDescription = "Break-in toggle" }
                )
            }

            Spacer(Modifier.height(8.dp))
            // AGC
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "AGC:",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(end = 8.dp)
                )
                listOf(Triple("F", 1, "Fast"), Triple("M", 2, "Medium"), Triple("S", 3, "Slow")).forEach { (label, speed, desc) ->
                    FilterChip(
                        selected = radioState.agcSpeed == speed,
                        onClick = { onAgc(speed) },
                        label = { Text(label) },
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .semantics { contentDescription = "AGC $desc" }
                    )
                }
            }
        }
    }
}

@Composable
private fun PttVuTunerRow(
    radioState: RadioState,
    txVuDb: Float,
    rxVuDb: Float,
    onPttDown: () -> Unit,
    onPttUp: () -> Unit,
    onTune: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var txDurationSec by remember { mutableIntStateOf(0) }
    var pttActive by remember { mutableStateOf(false) }

    LaunchedEffect(radioState.pttOn) {
        pttActive = radioState.pttOn
        if (radioState.pttOn) {
            txDurationSec = 0
            while (pttActive) {
                delay(1000)
                txDurationSec++
            }
        } else {
            txDurationSec = 0
        }
    }

    val pttColor by animateColorAsState(
        targetValue = if (radioState.pttOn) Color(0xFFF44336) else MaterialTheme.colorScheme.primary,
        animationSpec = tween(100),
        label = "pttColor"
    )

    val tunerSpinning = radioState.tuning
    val infiniteTransition = rememberInfiniteTransition(label = "tuner")
    val tunerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (tunerSpinning) 1000 else Int.MAX_VALUE, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tunerAngle"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // VU meters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VuBarRow("TX", txVuDb, Modifier.weight(1f))
            VuBarRow("RX", rxVuDb, Modifier.weight(1f))
        }

        // PTT + Tune
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // TUNE button
            Button(
                onClick = onTune,
                enabled = !radioState.pttOn,
                modifier = Modifier
                    .size(72.dp)
                    .semantics { contentDescription = "Start antenna tuner" }
            ) {
                if (tunerSpinning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("TUNE", fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }

            Spacer(Modifier.width(24.dp))

            // PTT Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(pttColor)
                        .border(
                            width = if (radioState.pttOn) 4.dp else 2.dp,
                            color = if (radioState.pttOn) Color(0xFFB71C1C) else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onPttDown()
                                    tryAwaitRelease()
                                    onPttUp()
                                }
                            )
                        }
                        .semantics {
                            contentDescription = if (radioState.pttOn)
                                "PTT active, transmitting for $txDurationSec seconds"
                            else
                                "PTT button, press and hold to transmit"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (radioState.pttOn) "TX" else "PTT",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        if (radioState.pttOn) {
                            Text(
                                text = "%d:%02d".format(txDurationSec / 60, txDurationSec % 60),
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VuBarRow(label: String, dbValue: Float, modifier: Modifier = Modifier) {
    val normalized = ((dbValue + 60f) / 60f).coerceIn(0f, 1f)
    val animNorm by animateFloatAsState(normalized, tween(80), label = "vu_$label")
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(24.dp)
        )
        LinearProgressIndicator(
            progress = { animNorm },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .semantics { contentDescription = "$label VU meter: ${dbValue.toInt()} dBFS" },
            color = when {
                normalized > 0.9f -> Color(0xFFF44336)
                normalized > 0.7f -> Color(0xFFFF9800)
                else -> Color(0xFF4CAF50)
            }
        )
    }
}

@Composable
private fun DialKnob(
    onSteps: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSteps by rememberUpdatedState(onSteps)
    var indicatorDeg by remember { mutableFloatStateOf(-90f) }
    var lastAngle by remember { mutableFloatStateOf(0f) }
    var accumDeg by remember { mutableFloatStateOf(0f) }

    val knobColor = MaterialTheme.colorScheme.primaryContainer
    val rimColor = MaterialTheme.colorScheme.outline
    val dotColor = MaterialTheme.colorScheme.onPrimaryContainer

    Canvas(
        modifier = modifier
            .size(72.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        lastAngle = atan2(pos.y - cy, pos.x - cx)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val angle = atan2(change.position.y - cy, change.position.x - cx)
                        var delta = angle - lastAngle
                        if (delta > PI.toFloat()) delta -= (2 * PI).toFloat()
                        if (delta < -PI.toFloat()) delta += (2 * PI).toFloat()
                        lastAngle = angle
                        val deg = delta * (180f / PI.toFloat())
                        accumDeg += deg
                        indicatorDeg += deg
                        val steps = (accumDeg / 5f).toInt()
                        if (steps != 0) {
                            currentOnSteps(steps)
                            accumDeg -= steps * 5f
                        }
                    }
                )
            }
            .semantics { contentDescription = "VFO dial — rotate to tune frequency" }
    ) {
        val r = size.minDimension / 2f
        val notches = 36
        for (i in 0 until notches) {
            val a = (i * 360f / notches) * (PI.toFloat() / 180f)
            val inner = r * 0.82f
            val outer = r * 0.97f
            drawLine(
                color = rimColor.copy(alpha = 0.55f),
                start = Offset(center.x + inner * cos(a), center.y + inner * sin(a)),
                end = Offset(center.x + outer * cos(a), center.y + outer * sin(a)),
                strokeWidth = if (i % 3 == 0) 2.5f else 1.2f,
            )
        }
        drawCircle(color = knobColor, radius = r * 0.78f)
        drawCircle(color = rimColor, radius = r * 0.78f, style = Stroke(width = 2f))
        val rad = indicatorDeg * (PI.toFloat() / 180f)
        val dotR = r * 0.55f
        drawCircle(
            color = dotColor,
            radius = 5f,
            center = Offset(center.x + dotR * cos(rad), center.y + dotR * sin(rad)),
        )
    }
}

@Composable
private fun FrequencyInputDialog(
    currentHz: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var input by remember { mutableStateOf((currentHz / 1000.0).toLong().toString()) }
    var parseError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter Frequency") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        parseError = false
                    },
                    label = { Text("Frequency (kHz)") },
                    isError = parseError,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Frequency input in kilohertz" }
                )
                if (parseError) {
                    Text(
                        "Enter a valid frequency in kHz (e.g. 14225)",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val khz = input.trim().toLongOrNull()
                    if (khz == null || khz < 100 || khz > 1_300_000) {
                        parseError = true
                    } else {
                        onConfirm(khz * 1000L)
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Confirm frequency entry" }
            ) { Text("Go") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.semantics { contentDescription = "Cancel frequency entry" }
            ) { Text("Cancel") }
        }
    )
}
