package com.neccit.ic705remote.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.civ.FunctionType
import com.neccit.ic705remote.civ.LevelType
import com.neccit.ic705remote.civ.MeterState
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.civ.commands.S9_PLUS_60_RAW
import com.neccit.ic705remote.civ.commands.S9_RAW
import com.neccit.ic705remote.civ.commands.toSMeterString
import com.neccit.ic705remote.civ.commands.toSwr
import com.neccit.ic705remote.network.model.LinkStats
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.settings.PttMode
import com.neccit.ic705remote.ui.components.DialKnob
import com.neccit.ic705remote.ui.components.LevelBar
import com.neccit.ic705remote.ui.components.SectionCard
import com.neccit.ic705remote.ui.components.SnackbarMessage
import com.neccit.ic705remote.ui.components.TuningStep
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.ui.components.formatKhz
import com.neccit.ic705remote.ui.components.parseKhz
import com.neccit.ic705remote.ui.theme.StatusColors
import com.neccit.ic705remote.viewmodel.Band
import com.neccit.ic705remote.viewmodel.MAX_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MIN_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainControlScreen(
    onNavigateSpectrum: () -> Unit,
    onNavigateMemory: () -> Unit,
    onNavigateLog: () -> Unit,
    onNavigateSettings: () -> Unit,
    onDisconnected: () -> Unit,
    viewModel: MainControlViewModel = hiltViewModel(),
) {
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    RequestPermissions()

    LaunchedEffect(sessionState) {
        if (sessionState is SessionState.Idle || sessionState is SessionState.Error) onDisconnected()
    }
    // Never leave the transmitter keyed with no visible way to release it.
    DisposableEffect(Unit) { onDispose { viewModel.setPtt(false) } }

    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    val setPtt: (Boolean) -> Unit = { on ->
        viewModel.setPtt(on)
        if (settings.haptics) {
            vibrator?.vibrate(VibrationEffect.createOneShot(if (on) 30 else 20, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessage(message, snackbar, viewModel::clearMessage)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { ConnectionTitle(sessionState, viewModel.stats) },
                actions = {
                    IconButton(onClick = onNavigateSpectrum) { Icon(Icons.Default.GraphicEq, "Spectrum") }
                    IconButton(onClick = onNavigateMemory) { Icon(Icons.Default.Bookmarks, "Memory channels") }
                    IconButton(onClick = onNavigateLog) { Icon(Icons.AutoMirrored.Filled.MenuBook, "QSO log") }
                    OverflowMenu(onNavigateSettings, viewModel::disconnect)
                },
            )
        },
        // Outside the scrolling list: PTT has to stay under the thumb at all times.
        bottomBar = {
            TransmitBar(
                radioState = radioState,
                pttMode = settings.pttMode,
                enabled = sessionState is SessionState.Streaming,
                txLevel = viewModel.txLevel,
                rxLevel = viewModel.rxLevel,
                onPtt = setPtt,
                onTune = viewModel::startTuner,
            )
        },
    ) { innerPadding ->
        val main: LazyListScope.() -> Unit = {
            item(key = "freq") {
                FrequencyCard(radioState.frequencyHz, viewModel::tuneBy, viewModel::setFrequency)
            }
            item(key = "meters") { MetersCard(viewModel.meters, radioState.pttOn) }
            item(key = "band") { BandCard(Band.of(radioState.frequencyHz), viewModel::selectBand) }
        }
        val side: LazyListScope.(wrapModes: Boolean) -> Unit = { wrapModes ->
            item(key = "mode") { ModeCard(radioState, viewModel, wrapModes) }
            item(key = "functions") { FunctionsCard(radioState, viewModel) }
        }
        val levels: LazyListScope.() -> Unit = {
            item(key = "levels") { LevelsCard(radioState, viewModel::setLevel) }
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            if (maxWidth >= TWO_COLUMN_MIN_WIDTH) {
                Row(Modifier.fillMaxSize()) {
                    CardColumn(Modifier.weight(0.7f)) { main(); levels() }
                    CardColumn(Modifier.weight(0.3f)) { side(true) }
                }
            } else {
                CardColumn { main(); side(false); levels() }
            }
        }
    }
}

/** Tablets, and most phones held sideways. */
private val TWO_COLUMN_MIN_WIDTH = 600.dp

@Composable
private fun CardColumn(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) = LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

@Composable
private fun RequestPermissions() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    LaunchedEffect(Unit) {
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) launcher.launch(wanted.toTypedArray())
    }
}

@Composable
private fun ConnectionTitle(state: SessionState, stats: StateFlow<LinkStats>) {
    val link by stats.collectAsStateWithLifecycle()
    val connected = state is SessionState.Streaming
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(if (connected) StatusColors.Good else StatusColors.Bad, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(if (connected) "Connected" else "Offline", style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (connected && link.rttMs > 0f) {
                Text(
                    "${link.rttMs.toInt()} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OverflowMenu(onSettings: () -> Unit, onDisconnect: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, "More") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Settings") }, onClick = { expanded = false; onSettings() })
            DropdownMenuItem(
                text = { Text("Disconnect", color = MaterialTheme.colorScheme.error) },
                onClick = { expanded = false; onDisconnect() },
            )
        }
    }
}

// ── Frequency ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrequencyCard(hz: Long, onTuneBy: (Long) -> Unit, onSetFrequency: (Long) -> Unit) {
    var step by rememberSaveable { mutableStateOf(TuningStep.KHZ1) }
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val tuneSteps by rememberUpdatedState<(Int) -> Unit> { steps -> onTuneBy(steps * step.hz) }

    SectionCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildAnnotatedString {
                    val dim = MaterialTheme.colorScheme.onSurfaceVariant
                    val text = formatFrequency(hz)
                    append(text.dropLast(4))
                    withStyle(SpanStyle(color = dim, fontSize = 26.sp)) { append(text.takeLast(4)) }
                },
                fontFamily = FontFamily.Monospace,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        var dragged = 0f
                        val pxPerStep = 8.dp.toPx()
                        detectVerticalDragGestures(onDragStart = { dragged = 0f }) { change, dy ->
                            change.consume()
                            dragged -= dy
                            val steps = (dragged / pxPerStep).toInt()
                            if (steps != 0) {
                                dragged -= steps * pxPerStep
                                tuneSteps(steps)
                            }
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { showDialog = true } }
                    .semantics {
                        contentDescription = "Frequency ${formatKhz(hz)} kilohertz"
                        role = Role.Button
                        onClick("Enter frequency") { showDialog = true; true }
                    },
            )
            Spacer(Modifier.width(8.dp))
            DialKnob(onSteps = { tuneSteps(it) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TuningStep.entries.forEach { s ->
                FilterChip(selected = s == step, onClick = { step = s }, label = { Text(s.label) })
            }
        }
    }

    if (showDialog) {
        FrequencyDialog(hz, onDismiss = { showDialog = false }, onConfirm = { onSetFrequency(it); showDialog = false })
    }
}

@Composable
private fun FrequencyDialog(currentHz: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var input by rememberSaveable { mutableStateOf(formatKhz(currentHz)) }
    val parsed = parseKhz(input, MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter frequency") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Frequency (kHz)") },
                supportingText = { Text("For example 14074.5") },
                isError = parsed == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null) { Text("Tune") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ── Meters ──────────────────────────────────────────────────────────────────

@Composable
private fun MetersCard(meters: StateFlow<MeterState>, transmitting: Boolean) {
    // Collected here so several updates a second recompose only this card.
    val m by meters.collectAsStateWithLifecycle()
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("S-meter", style = MaterialTheme.typography.labelMedium)
            Text(
                m.sMeter.toSMeterString(),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column {
            LevelBar(
                value = m.sMeter / S9_PLUS_60_RAW.toFloat(),
                color = if (m.sMeter > S9_RAW) StatusColors.Warning else StatusColors.Good,
                thickness = 14.dp,
            )
            SMeterScale()
        }
        // Always shown, so the layout doesn't jump when PTT is pressed.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val swr = m.swr.toSwr()
            val swrText = when {
                !transmitting -> "SWR"
                swr.isInfinite() -> "SWR >3"
                else -> String.format(Locale.ROOT, "SWR %.1f", swr)
            }
            TxMeter("PWR", m.power, warnAt = 256, Modifier.weight(1f))
            TxMeter(swrText, m.swr, warnAt = 80, Modifier.weight(1f)) // SWR 2.0
            TxMeter("ALC", m.alc, warnAt = 120, Modifier.weight(1f))
            TxMeter("COMP", m.comp, warnAt = 200, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SMeterScale() {
    // Weights are the raw distance from the previous mark, so labels line up with the bar.
    val s = S9_RAW / 9f
    val over = (S9_PLUS_60_RAW - S9_RAW) / 3f
    val marks = listOf("1" to s, "3" to 2 * s, "5" to 2 * s, "7" to 2 * s, "9" to 2 * s, "+20" to over, "+40" to over, "+60" to over)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        marks.forEach { (label, weight) ->
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(weight),
            )
        }
    }
}

@Composable
private fun TxMeter(label: String, raw: Int, warnAt: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LevelBar(raw / 255f, if (raw >= warnAt) StatusColors.Bad else MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

// ── Band, mode, VFO ─────────────────────────────────────────────────────────

@Composable
private fun BandCard(current: Band?, onSelect: (Band) -> Unit) = SectionCard(title = "Band") {
    ScrollToSelectedRow(Band.entries, current) { band ->
        FilterChip(selected = band == current, onClick = { onSelect(band) }, label = { Text(band.label) })
    }
}

/** Horizontal chips that keep the selected one in view, e.g. after a change on the radio itself. */
@Composable
private fun <T : Any> ScrollToSelectedRow(options: List<T>, selected: T?, chip: @Composable (T) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = options.indexOf(selected)
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.animateScrollToItem(index)
        }
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(options) { chip(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeCard(state: RadioState, vm: MainControlViewModel, wrapModes: Boolean) = SectionCard(title = "Mode") {
    val modeChip: @Composable (RadioMode) -> Unit = { mode ->
        FilterChip(
            selected = state.mode == mode,
            onClick = { vm.setMode(mode, state.filter) },
            label = { Text(mode.label) },
        )
    }
    if (wrapModes) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { RadioMode.entries.forEach { modeChip(it) } }
    } else {
        ScrollToSelectedRow(RadioMode.entries, state.mode, modeChip)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..3).forEach { f ->
            FilterChip(selected = state.filter == f, onClick = { vm.setMode(state.mode, f) }, label = { Text("FIL$f") })
        }
        FilterChip(selected = state.dataMode, onClick = { vm.setDataMode(!state.dataMode) }, label = { Text("DATA") })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = state.activeVfo == 0, onClick = { vm.selectVfo(0) }, label = { Text("VFO A") })
        FilterChip(selected = state.activeVfo == 1, onClick = { vm.selectVfo(1) }, label = { Text("VFO B") })
        FilterChip(selected = state.splitOn, onClick = { vm.setSplit(!state.splitOn) }, label = { Text("SPLIT") })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = vm::equalizeVfo, modifier = Modifier.weight(1f)) { Text("A=B") }
        FilledTonalButton(onClick = vm::swapVfo, modifier = Modifier.weight(1f)) { Text("A<>B") }
    }
}

// ── Functions and levels ────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FunctionsCard(state: RadioState, vm: MainControlViewModel) = SectionCard(title = "Functions") {
    @Composable
    fun Toggle(label: String, on: Boolean, type: FunctionType) = FilterChip(
        selected = on,
        onClick = { vm.setFunction(type, if (on) 0 else 1) },
        label = { Text(label) },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Toggle("NB", state.nbOn, FunctionType.NB)
        Toggle("NR", state.nrOn, FunctionType.NR)
        Toggle("NOTCH", state.notchOn, FunctionType.NOTCH)
        Toggle("COMP", state.compOn, FunctionType.COMP)
        Toggle("VOX", state.voxOn, FunctionType.VOX)
        Toggle("MON", state.monitorOn, FunctionType.MONITOR)
        Toggle("BK-IN", state.bkInOn, FunctionType.BK_IN)
        FilterChip(selected = state.attOn, onClick = { vm.setAttenuator(!state.attOn) }, label = { Text("ATT") })
    }
    ChoiceRow("Preamp", listOf("Off" to 0, "1" to 1, "2" to 2), state.preamp) { vm.setFunction(FunctionType.PREAMP, it) }
    ChoiceRow("AGC", listOf("Fast" to 1, "Mid" to 2, "Slow" to 3), state.agcSpeed) { vm.setFunction(FunctionType.AGC, it) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(label: String, options: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(56.dp).align(Alignment.CenterVertically),
        )
        options.forEach { (text, value) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(text) })
        }
    }
}

@Composable
private fun LevelsCard(state: RadioState, onLevel: (LevelType, Int) -> Unit) = SectionCard(title = "Levels") {
    Column {
        LevelSlider("AF", state.afGain) { onLevel(LevelType.AF_GAIN, it) }
        LevelSlider("RF", state.rfGain) { onLevel(LevelType.RF_GAIN, it) }
        LevelSlider("SQL", state.squelch) { onLevel(LevelType.SQL, it) }
        LevelSlider("MIC", state.micGain) { onLevel(LevelType.MIC, it) }
        LevelSlider("PWR", state.rfPower) { onLevel(LevelType.RF_POWER, it) }
        LevelSlider("COMP", state.compLevel) { onLevel(LevelType.COMP, it) }
    }
}

@Composable
private fun LevelSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(48.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f).semantics { contentDescription = "$label level" },
        )
        Text(
            "${value * 100 / 255}%",
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(48.dp),
        )
    }
}

// ── Transmit bar ────────────────────────────────────────────────────────────

@Composable
private fun TransmitBar(
    radioState: RadioState,
    pttMode: PttMode,
    enabled: Boolean,
    txLevel: StateFlow<Float>,
    rxLevel: StateFlow<Float>,
    onPtt: (Boolean) -> Unit,
    onTune: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AudioLevel("TX", txLevel)
                AudioLevel("RX", rxLevel)
                OutlinedButton(
                    onClick = onTune,
                    enabled = enabled && !radioState.pttOn && !radioState.tuning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (radioState.tuning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("TUNE", maxLines = 1)
                }
            }
            PttButton(radioState.pttOn, pttMode, enabled, onPtt, Modifier.weight(1f).height(92.dp))
        }
    }
}

@Composable
private fun AudioLevel(label: String, level: StateFlow<Float>) {
    val value by level.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(22.dp))
        LevelBar(
            value,
            color = when {
                value > 0.9f -> StatusColors.Bad
                value > 0.75f -> StatusColors.Warning
                else -> StatusColors.Good
            },
        )
    }
}

@Composable
private fun PttButton(
    transmitting: Boolean,
    mode: PttMode,
    enabled: Boolean,
    onPtt: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnPtt by rememberUpdatedState(onPtt)
    val currentTransmitting by rememberUpdatedState(transmitting)
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(transmitting) {
        seconds = 0
        while (transmitting) {
            delay(1000)
            seconds++
        }
    }

    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        when {
            transmitting -> StatusColors.Bad
            enabled -> colors.primary
            else -> colors.surfaceVariant
        },
        label = "ptt",
    )
    val foreground = when {
        transmitting -> Color.White
        enabled -> colors.onPrimary
        else -> colors.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(background)
            .border(2.dp, if (transmitting) Color.White else colors.outline, MaterialTheme.shapes.medium)
            .pointerInput(mode, enabled) {
                if (!enabled) return@pointerInput
                if (mode == PttMode.TOGGLE) {
                    detectTapGestures { currentOnPtt(!currentTransmitting) }
                } else {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        currentOnPtt(true)
                        // finally: also unkeys if the gesture is cancelled or the button goes away.
                        try {
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            currentOnPtt(false)
                        }
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = "Push to talk"
                stateDescription = if (transmitting) "Transmitting" else "Receiving"
                role = Role.Button
                // Screen readers can't hold a button, so for them it toggles.
                if (enabled) onClick(if (transmitting) "Stop transmitting" else "Transmit") {
                    currentOnPtt(!currentTransmitting)
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (transmitting) "TX" else "PTT", color = foreground, fontWeight = FontWeight.Bold, fontSize = 28.sp)
        if (transmitting) {
            Text(
                String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
                color = foreground,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
            )
        }
    }
}
