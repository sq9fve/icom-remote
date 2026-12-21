package com.neccit.ic705remote.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import com.neccit.ic705remote.ui.components.DropdownButton
import com.neccit.ic705remote.ui.components.LevelBar
import com.neccit.ic705remote.ui.components.ScopePanel
import com.neccit.ic705remote.ui.components.SectionCard
import com.neccit.ic705remote.ui.components.SnackbarMessage
import com.neccit.ic705remote.ui.components.TuningRuler
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.ui.components.formatKhz
import com.neccit.ic705remote.ui.components.parseKhz
import com.neccit.ic705remote.ui.components.rememberScopeState
import com.neccit.ic705remote.ui.theme.FrequencyFont
import com.neccit.ic705remote.ui.theme.StatusColors
import com.neccit.ic705remote.viewmodel.Band
import com.neccit.ic705remote.viewmodel.MAX_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MIN_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainControlScreen(
    onNavigateSpectrum: () -> Unit,
    onNavigateMemory: () -> Unit,
    onNavigateLog: () -> Unit,
    onNavigateSettings: () -> Unit,
    onExit: () -> Unit,
    onDisconnected: () -> Unit,
    viewModel: MainControlViewModel = hiltViewModel(),
) {
    val muted by viewModel.muted.collectAsStateWithLifecycle()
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
    val recordingMessage by viewModel.recordingMessage.collectAsStateWithLifecycle()
    SnackbarMessage(recordingMessage, snackbar, viewModel::clearRecordingMessage)
    val recordingStartedMs by viewModel.recordingStartedMs.collectAsStateWithLifecycle()

    val connected = sessionState is SessionState.Streaming
    val scope = rememberScopeState(viewModel, active = connected && settings.showWaterfall)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            ControlBar(
                sessionState = sessionState,
                stats = viewModel.stats,
                band = Band.of(radioState.frequencyHz),
                onBand = viewModel::selectBand,
                actions = listOf(
                    "MEMORY" to onNavigateMemory,
                    "LOG" to onNavigateLog,
                    "SPECTRUM" to onNavigateSpectrum,
                    "SETTINGS" to onNavigateSettings,
                    "DISCONNECT" to viewModel::disconnect,
                    "EXIT" to onExit,
                ),
            )
        },
        // Outside the scrolling list: PTT has to stay under the thumb at all times.
        bottomBar = {
            TransmitBar(
                radioState = radioState,
                pttMode = settings.pttMode,
                enabled = connected,
                txLevel = viewModel.txLevel,
                onPtt = setPtt,
                onTune = viewModel::startTuner,
                muted = muted,
                onToggleMute = viewModel::toggleMute,
                recording = recordingStartedMs != null,
                recordingElapsedMs = viewModel::recordingElapsedMs,
                onToggleRecording = viewModel::toggleRecording,
            )
        },
    ) { innerPadding ->
        val main: LazyListScope.(frequencyHeight: Dp, tabHeight: Dp) -> Unit = { frequencyHeight, tabHeight ->
            item(key = "freq") {
                FrequencyCard(
                    radioState.frequencyHz, viewModel.meters, radioState.pttOn, frequencyHeight, viewModel::tuneBy, viewModel::setFrequency,
                )
            }
            item(key = "tabs") {
                TabCard(settings.showWaterfall, viewModel::setShowWaterfall, Modifier.height(tabHeight)) { waterfall ->
                    if (waterfall) {
                        ScopePanel(scope, connected, radioState.frequencyHz, viewModel, Modifier.padding(top = 4.dp))
                    } else {
                        Levels(radioState, viewModel::setLevel)
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            if (maxWidth >= TWO_COLUMN_MIN_WIDTH) {
                // Sized to fill the screen exactly, so neither column scrolls on a tablet. The columns
                // stay scrollable only as a fallback for very small windows.
                val frequencyHeight = (maxHeight * 0.36f).coerceIn(150.dp, 216.dp)
                val padding = 24.dp + 16.dp + 8.dp // inside the frequency card, around the column, between cards
                val tabHeight = (maxHeight - frequencyHeight - padding).coerceAtLeast(220.dp)
                Row(Modifier.fillMaxSize()) {
                    CardColumn(Modifier.weight(0.7f)) { main(frequencyHeight, tabHeight) }
                    BoxWithConstraints(Modifier.weight(0.3f)) {
                        // Buttons take whatever height is there, so the column fits without scrolling.
                        val columns = if (maxWidth < 280.dp) 3 else 4
                        val cell = ((maxHeight - SIDE_FIXED_HEIGHT) / sideRows(columns)).coerceIn(28.dp, 48.dp)
                        CardColumn { sideCards(radioState, viewModel, columns, cell) }
                    }
                }
            } else {
                CardColumn { main(216.dp, 380.dp); sideCards(radioState, viewModel, columns = 4, cell = 44.dp) }
            }
        }
    }
}

/** Tablets, and most phones held sideways. */
private val TWO_COLUMN_MIN_WIDTH = 600.dp

@Composable
private fun CardColumn(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) = LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(8.dp),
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
private fun ConnectionTitle(state: SessionState, stats: StateFlow<LinkStats>, compact: Boolean) {
    val link by stats.collectAsStateWithLifecycle()
    val connected = state is SessionState.Streaming
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(if (connected) StatusColors.Good else StatusColors.Bad, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column {
            if (!compact) Text(if (connected) "Connected" else "Offline", style = MaterialTheme.typography.titleMedium, maxLines = 1)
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

/** Text buttons; the ones that don't fit move into a MENU button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlBar(
    sessionState: SessionState,
    stats: StateFlow<LinkStats>,
    band: Band?,
    onBand: (Band) -> Unit,
    actions: List<Pair<String, () -> Unit>>,
) = BoxWithConstraints {
    val inline = when {
        maxWidth >= 960.dp -> actions.size
        maxWidth >= 720.dp -> 3
        else -> 0
    }
    val compact = maxWidth < TWO_COLUMN_MIN_WIDTH
    TopAppBar(
        title = { ConnectionTitle(sessionState, stats, compact) },
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DropdownButton(if (compact) band?.label ?: "BAND" else "BAND ${band?.label.orEmpty()}", Band.entries, band, { it.label }, onSelect = onBand)
                actions.take(inline).forEach { (label, onClick) -> BarButton(label, onClick) }
                val rest = actions.drop(inline)
                if (rest.isNotEmpty()) {
                    DropdownButton("MENU", rest, null, { it.first }) { it.second() }
                }
            }
            Spacer(Modifier.width(8.dp))
        },
    )
}

@Composable
private fun BarButton(label: String, onClick: () -> Unit) =
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(label, maxLines = 1) }

// ── Frequency ───────────────────────────────────────────────────────────────

/** Everything needed while tuning: frequency, all meters, and the ruler. */
@Composable
private fun FrequencyCard(
    hz: Long,
    meters: StateFlow<MeterState>,
    transmitting: Boolean,
    height: Dp,
    onTuneBy: (Long) -> Unit,
    onSetFrequency: (Long) -> Unit,
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }

    SectionCard {
        BoxWithConstraints {
            if (maxWidth >= 460.dp) {
                Row(
                    Modifier.fillMaxWidth().height(height),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        FrequencyText(hz, onTuneBy) { showDialog = true }
                        SMeter(meters)
                        TxMeters(meters, transmitting, columns = 4)
                    }
                    TuningRuler(onTuneBy, Modifier.fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FrequencyText(hz, onTuneBy) { showDialog = true }
                    Row(Modifier.height(height), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                            SMeter(meters)
                            TxMeters(meters, transmitting, columns = 2)
                        }
                        TuningRuler(onTuneBy, Modifier.fillMaxHeight())
                    }
                }
            }
        }
    }

    if (showDialog) {
        FrequencyDialog(hz, onDismiss = { showDialog = false }, onConfirm = { onSetFrequency(it); showDialog = false })
    }
}

/** As large as the space allows. Drag up or down to tune by 1 kHz, tap to type. */
@Composable
private fun FrequencyText(hz: Long, onTuneBy: (Long) -> Unit, onClick: () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val currentOnTuneBy by rememberUpdatedState(onTuneBy)
    val text = formatFrequency(hz)
    val style = TextStyle(fontFamily = FrequencyFont, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // Measured with the widest digits, so the size doesn't change while tuning.
    val fontSize = remember(text.length, maxWidth, density) {
        val sample = text.replace(Regex("[0-9]"), "0")
        val reference = 50.sp
        val width = measurer.measure(sample.dropLast(4), style.copy(fontSize = reference)).size.width +
            measurer.measure(sample.takeLast(4), style.copy(fontSize = reference * 0.7f)).size.width
        with(density) { minOf(reference.toPx() * maxWidth.toPx() * 0.97f / width, 88.dp.toPx()).toSp() }
    }
    Text(
        text = buildAnnotatedString {
            append(text.dropLast(4))
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = fontSize * 0.7f)) {
                append(text.takeLast(4))
            }
        },
        style = style,
        fontSize = fontSize,
        lineHeight = fontSize * 1.1f,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var dragged = 0f
                val pxPerStep = 8.dp.toPx()
                detectVerticalDragGestures(onDragStart = { dragged = 0f }) { change, dy ->
                    change.consume()
                    dragged -= dy
                    val steps = (dragged / pxPerStep).toInt()
                    if (steps != 0) {
                        dragged -= steps * pxPerStep
                        currentOnTuneBy(steps * 1_000L)
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .semantics {
                contentDescription = "Frequency ${formatKhz(hz)} kilohertz"
                role = Role.Button
                onClick("Enter frequency") { onClick(); true }
            },
    )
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

// Both collect the readings themselves, so several updates a second recompose only the meters.

@Composable
private fun SMeter(meters: StateFlow<MeterState>) {
    val m by meters.collectAsStateWithLifecycle()
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("S-meter", style = MaterialTheme.typography.labelMedium)
            Text(
                m.sMeter.toSMeterString(),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        LevelBar(
            value = m.sMeter / S9_PLUS_60_RAW.toFloat(),
            color = if (m.sMeter > S9_RAW) StatusColors.Warning else StatusColors.Good,
            thickness = 12.dp,
        )
        SMeterTicks()
        SMeterScale()
    }
}

@Composable
private fun TxMeters(meters: StateFlow<MeterState>, transmitting: Boolean, columns: Int) {
    val m by meters.collectAsStateWithLifecycle()
    val swr = m.swr.toSwr()
    val swrText = when {
        !transmitting -> "SWR"
        swr.isInfinite() -> "SWR >3"
        else -> String.format(Locale.ROOT, "SWR %.1f", swr)
    }
    val all = listOf(
        TxReading("PWR", m.power, warnAt = 256),
        TxReading(swrText, m.swr, warnAt = 80), // SWR 2.0
        TxReading("ALC", m.alc, warnAt = 120),
        TxReading("COMP", m.comp, warnAt = 200),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { TxMeter(it, Modifier.weight(1f)) }
            }
        }
    }
}

private class TxReading(val label: String, val raw: Int, val warnAt: Int)

/** A mark for every S-unit and every 10 dB above S9; the labelled ones are longer. */
@Composable
private fun SMeterTicks() {
    val normal = MaterialTheme.colorScheme.onSurfaceVariant
    val over = StatusColors.Warning
    Canvas(Modifier.fillMaxWidth().padding(top = 3.dp).height(9.dp)) {
        fun tick(raw: Float, long: Boolean, color: Color) {
            val stroke = (if (long) 2.dp else 1.dp).toPx()
            val x = (size.width * raw / S9_PLUS_60_RAW).coerceIn(stroke / 2, size.width - stroke / 2)
            drawLine(color, Offset(x, 0f), Offset(x, size.height * if (long) 1f else 0.6f), stroke)
        }
        for (s in 0..9) tick(S9_RAW * s / 9f, long = s % 2 == 1, normal)
        for (tens in 1..6) {
            tick(S9_RAW + (S9_PLUS_60_RAW - S9_RAW) * tens / 6f, long = tens % 2 == 0, over)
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
private fun TxMeter(reading: TxReading, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(reading.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    LevelBar(
        reading.raw / 255f,
        if (reading.raw >= reading.warnAt) StatusColors.Bad else MaterialTheme.colorScheme.primary,
        thickness = 8.dp,
    )
}

// ── Mode, filter, VFO, functions ────────────────────────────────────────────

private class Cell(val label: String, val selected: Boolean = false, val onClick: () -> Unit)

private val CELL_GAP = 6.dp
private const val MODE_CELLS = 11 // ten modes and DATA
private const val FUNCTION_CELLS = 8

private fun rowsFor(cells: Int, columns: Int) = (cells + columns - 1) / columns

/** Rows in [sideCards]: modes, FIL, two for VFO; functions, preamp, AGC. */
private fun sideRows(columns: Int) = rowsFor(MODE_CELLS, columns) + 3 + rowsFor(FUNCTION_CELLS, columns) + 2

/** Column and card padding, the space between the cards, and the gaps between at most 12 rows. */
private val SIDE_FIXED_HEIGHT = 16.dp + 40.dp + 8.dp + CELL_GAP * 10

private fun LazyListScope.sideCards(state: RadioState, vm: MainControlViewModel, columns: Int, cell: Dp) {
    item(key = "mode") {
        GridCard {
            val modes = RadioMode.entries.map { Cell(it.label, state.mode == it) { vm.setMode(it, state.filter) } }
            CellSection(
                "MODE", cell,
                (modes + Cell("DATA", state.dataMode) { vm.setDataMode(!state.dataMode) }).chunked(columns), columns,
            )
            CellSection(
                "FIL", cell,
                listOf((1..3).map { Cell("FIL$it", state.filter == it) { vm.setMode(state.mode, it) } }),
            )
            CellSection(
                "VFO", cell,
                listOf(
                    listOf(
                        Cell("A", state.activeVfo == 0) { vm.selectVfo(0) },
                        Cell("B", state.activeVfo == 1) { vm.selectVfo(1) },
                        Cell("SPLIT", state.splitOn) { vm.setSplit(!state.splitOn) },
                    ),
                    listOf(Cell("A=B", onClick = vm::equalizeVfo), Cell("A<>B", onClick = vm::swapVfo)),
                ),
            )
        }
    }
    item(key = "functions") {
        GridCard {
            fun toggle(label: String, on: Boolean, type: FunctionType) =
                Cell(label, on) { vm.setFunction(type, if (on) 0 else 1) }
            CellSection(
                "FUNC", cell,
                listOf(
                    toggle("NB", state.nbOn, FunctionType.NB),
                    toggle("NR", state.nrOn, FunctionType.NR),
                    toggle("NOTCH", state.notchOn, FunctionType.NOTCH),
                    toggle("COMP", state.compOn, FunctionType.COMP),
                    toggle("VOX", state.voxOn, FunctionType.VOX),
                    toggle("MON", state.monitorOn, FunctionType.MONITOR),
                    toggle("BK-IN", state.bkInOn, FunctionType.BK_IN),
                    Cell("ATT", state.attOn) { vm.setAttenuator(!state.attOn) },
                ).chunked(columns),
                columns,
            )
            fun choice(type: FunctionType, current: Int, options: List<Pair<String, Int>>) =
                listOf(options.map { (text, value) -> Cell(text, current == value) { vm.setFunction(type, value) } })
            CellSection("PRE", cell, choice(FunctionType.PREAMP, state.preamp, listOf("OFF" to 0, "1" to 1, "2" to 2)))
            CellSection("AGC", cell, choice(FunctionType.AGC, state.agcSpeed, listOf("FAST" to 1, "MID" to 2, "SLOW" to 3)))
        }
    }
}

/** Rows of buttons with the section's name running up the left side. */
@Composable
private fun CellSection(label: String, cell: Dp, rows: List<List<Cell>>, columns: Int? = null) {
    val height = cell * rows.size + CELL_GAP * (rows.size - 1)
    Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        Box(
            Modifier
                .size(20.dp, height)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.shapes.extraSmall),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                modifier = Modifier.vertical(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
            rows.forEach { CellRow(it, cell, columns ?: it.size) }
        }
    }
}

/** Turns the content 90 degrees, reading bottom to top, and swaps its measured size to match. */
private fun Modifier.vertical() = layout { measurable, _ ->
    val p = measurable.measure(Constraints())
    layout(p.height, p.width) {
        p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = -90f }
    }
}

@Composable
private fun GridCard(content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(CELL_GAP)) { content() }
}

/** Equal-width buttons; a short row is padded to [columns] so it lines up with the ones above. */
@Composable
private fun CellRow(cells: List<Cell>, height: Dp, columns: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        cells.forEach { CellButton(it, Modifier.weight(1f).height(height)) }
        repeat(columns - cells.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun CellButton(cell: Cell, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (cell.selected) StatusColors.Fill else colors.secondaryContainer)
            .semantics { selected = cell.selected }
            .clickable(role = Role.Button, onClick = cell.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            cell.label,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 0.sp,
            fontWeight = if (cell.selected) FontWeight.Bold else null,
            color = if (cell.selected) colors.onPrimary else colors.onSecondaryContainer,
            maxLines = 1,
            softWrap = false,
        )
    }
}

// ── Tabs ────────────────────────────────────────────────────────────────────

@Composable
private fun TabCard(
    waterfall: Boolean,
    onSelect: (waterfall: Boolean) -> Unit,
    modifier: Modifier,
    content: @Composable (waterfall: Boolean) -> Unit,
) = Card(modifier.fillMaxWidth()) {
    TabRow(selectedTabIndex = if (waterfall) 0 else 1, containerColor = Color.Transparent) {
        Tab(waterfall, onClick = { onSelect(true) }, text = { Text("WATERFALL") })
        Tab(!waterfall, onClick = { onSelect(false) }, text = { Text("LEVELS") })
    }
    content(waterfall)
}

@Composable
private fun Levels(state: RadioState, onLevel: (LevelType, Int) -> Unit) {
    val levels = listOf(
        Triple("AF", state.afGain, LevelType.AF_GAIN),
        Triple("RF", state.rfGain, LevelType.RF_GAIN),
        Triple("SQL", state.squelch, LevelType.SQL),
        Triple("MIC", state.micGain, LevelType.MIC),
        Triple("PWR", state.rfPower, LevelType.RF_POWER),
        Triple("COMP", state.compLevel, LevelType.COMP),
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        levels.forEach { (label, value, type) ->
            LevelSlider(label, value, Modifier.weight(1f)) { onLevel(type, it) }
        }
    }
}

@Composable
private fun LevelSlider(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
    onPtt: (Boolean) -> Unit,
    onTune: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    recording: Boolean,
    recordingElapsedMs: () -> Long,
    onToggleRecording: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        BoxWithConstraints {
            val controlsWidth = if (maxWidth >= TWO_COLUMN_MIN_WIDTH) 248.dp else 176.dp
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(controlsWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioLevel("MIC", txLevel)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val third = Modifier.weight(1f)
                        BottomButton(
                            "TUNE", third, enabled && !radioState.pttOn && !radioState.tuning,
                            busy = radioState.tuning, onClick = onTune,
                        )
                        BottomButton(if (muted) "MUTED" else "MUTE", third, active = muted, onClick = onToggleMute)
                        RecordButton(recording, recordingElapsedMs, enabled, onToggleRecording, third)
                    }
                }
                PttButton(radioState.pttOn, pttMode, enabled, onPtt, Modifier.weight(1f).height(92.dp))
            }
        }
    }
}

/** Red while [active]; a spinner replaces the label while [busy]. */
@Composable
private fun BottomButton(
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val padding = PaddingValues(0.dp)
    val text: @Composable () -> Unit = {
        Text(label, style = MaterialTheme.typography.labelLarge, letterSpacing = 0.sp, maxLines = 1, softWrap = false)
    }
    if (active) {
        Button(
            onClick, modifier.height(52.dp), enabled, shape,
            colors = ButtonDefaults.buttonColors(StatusColors.Bad, Color.White), contentPadding = padding,
        ) { text() }
    } else {
        OutlinedButton(onClick, modifier.height(52.dp), enabled, shape, contentPadding = padding) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else text()
        }
    }
}

@Composable
private fun RecordButton(recording: Boolean, elapsedMs: () -> Long, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val currentElapsed by rememberUpdatedState(elapsedMs)
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(recording) {
        while (recording) {
            seconds = (currentElapsed() / 1000).toInt()
            delay(250)
        }
    }
    val label = when {
        !recording -> "REC"
        seconds < 3600 -> String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
        else -> String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
    BottomButton(
        label,
        modifier.semantics { contentDescription = if (recording) "Stop recording" else "Record" },
        enabled || recording,
        active = recording,
        onClick = onClick,
    )
}

@Composable
private fun AudioLevel(label: String, level: StateFlow<Float>) {
    val value by level.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(30.dp))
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
            // Red already means "on air", so in the red palette the idle button stays dark.
            enabled && StatusColors.redOnly -> colors.primaryContainer
            enabled -> StatusColors.Fill
            else -> colors.surfaceVariant
        },
        label = "ptt",
    )
    val foreground = when {
        transmitting -> if (StatusColors.redOnly) Color.Black else Color.White
        enabled && StatusColors.redOnly -> colors.primary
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
