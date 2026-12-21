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
import androidx.compose.material3.FilterChip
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

    val connected = sessionState is SessionState.Streaming
    val scope = rememberScopeState(viewModel, active = connected && settings.showWaterfall)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            ControlBar(
                sessionState = sessionState,
                stats = viewModel.stats,
                band = Band.of(radioState.frequencyHz),
                waterfallShown = settings.showWaterfall,
                onBand = viewModel::selectBand,
                onToggleWaterfall = { viewModel.setShowWaterfall(!settings.showWaterfall) },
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
            )
        },
    ) { innerPadding ->
        val main: LazyListScope.() -> Unit = {
            item(key = "freq") {
                FrequencyCard(
                    radioState.frequencyHz, viewModel.meters, radioState.pttOn, viewModel::tuneBy, viewModel::setFrequency,
                )
            }
            if (settings.showWaterfall) item(key = "waterfall") {
                Card(Modifier.fillMaxWidth()) {
                    ScopePanel(scope, connected, radioState.frequencyHz, viewModel, Modifier.height(300.dp))
                }
            }
        }
        val levels: LazyListScope.() -> Unit = {
            item(key = "levels") { LevelsCard(radioState, viewModel::setLevel) }
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            if (maxWidth >= TWO_COLUMN_MIN_WIDTH) {
                Row(Modifier.fillMaxSize()) {
                    CardColumn(Modifier.weight(0.7f)) { main(); levels() }
                    BoxWithConstraints(Modifier.weight(0.3f)) {
                        // Buttons take whatever height is there, so the column fits without scrolling.
                        val columns = if (maxWidth < 280.dp) 3 else 4
                        val cell = ((maxHeight - SIDE_FIXED_HEIGHT) / sideRows(columns)).coerceIn(34.dp, 48.dp)
                        CardColumn { sideCards(radioState, viewModel, columns, cell) }
                    }
                }
            } else {
                CardColumn { main(); sideCards(radioState, viewModel, columns = 4, cell = 44.dp); levels() }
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
    waterfallShown: Boolean,
    onBand: (Band) -> Unit,
    onToggleWaterfall: () -> Unit,
    actions: List<Pair<String, () -> Unit>>,
) = BoxWithConstraints {
    val inline = when {
        maxWidth >= 960.dp -> actions.size
        maxWidth >= 720.dp -> 2
        else -> 0
    }
    val compact = maxWidth < TWO_COLUMN_MIN_WIDTH
    TopAppBar(
        title = { ConnectionTitle(sessionState, stats, compact) },
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DropdownButton(if (compact) band?.label ?: "BAND" else "BAND ${band?.label.orEmpty()}", Band.entries, band, { it.label }, onSelect = onBand)
                FilterChip(
                    selected = waterfallShown,
                    onClick = onToggleWaterfall,
                    label = { Text(if (compact) "WFALL" else "WATERFALL") },
                    modifier = Modifier.height(40.dp),
                    shape = CircleShape,
                )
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

private val FREQUENCY_CARD_HEIGHT = 200.dp

/** Everything needed while tuning: transmit meters, frequency with S-meter, and the ruler. */
@Composable
private fun FrequencyCard(
    hz: Long,
    meters: StateFlow<MeterState>,
    transmitting: Boolean,
    onTuneBy: (Long) -> Unit,
    onSetFrequency: (Long) -> Unit,
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }

    SectionCard {
        BoxWithConstraints {
            if (maxWidth >= 460.dp) {
                val roomy = maxWidth >= 640.dp
                Row(
                    Modifier.fillMaxWidth().height(FREQUENCY_CARD_HEIGHT),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TxMeters(meters, transmitting, Modifier.width(if (roomy) 120.dp else 88.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrequencyText(hz, onTuneBy) { showDialog = true }
                        SMeter(meters)
                    }
                    TuningRuler(onTuneBy, Modifier.fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FrequencyText(hz, onTuneBy) { showDialog = true }
                    SMeter(meters)
                    Row(
                        Modifier.height(FREQUENCY_CARD_HEIGHT),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TxMeters(meters, transmitting, Modifier.weight(1f))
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
        with(density) { minOf(reference.toPx() * maxWidth.toPx() * 0.97f / width, 60.dp.toPx()).toSp() }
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
        SMeterScale()
    }
}

@Composable
private fun TxMeters(meters: StateFlow<MeterState>, transmitting: Boolean, modifier: Modifier = Modifier) {
    val m by meters.collectAsStateWithLifecycle()
    val swr = m.swr.toSwr()
    val swrText = when {
        !transmitting -> "SWR"
        swr.isInfinite() -> "SWR >3"
        else -> String.format(Locale.ROOT, "SWR %.1f", swr)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TxMeter("PWR", m.power, warnAt = 256)
        TxMeter(swrText, m.swr, warnAt = 80) // SWR 2.0
        TxMeter("ALC", m.alc, warnAt = 120)
        TxMeter("COMP", m.comp, warnAt = 200)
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
private fun TxMeter(label: String, raw: Int, warnAt: Int) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    LevelBar(raw / 255f, if (raw >= warnAt) StatusColors.Bad else MaterialTheme.colorScheme.primary, thickness = 8.dp)
}

// ── Mode, filter, VFO, functions ────────────────────────────────────────────

private class Cell(val label: String, val selected: Boolean = false, val onClick: (() -> Unit)?)

private val CELL_GAP = 6.dp
private const val MODE_CELLS = 11 // ten modes and DATA
private const val FUNCTION_CELLS = 8

private fun rowsFor(cells: Int, columns: Int) = (cells + columns - 1) / columns

/** Modes, FIL, VFO, A=B; then functions, preamp, AGC. Must match [sideCards]. */
private fun sideRows(columns: Int) = rowsFor(MODE_CELLS, columns) + 3 + rowsFor(FUNCTION_CELLS, columns) + 2

/** Column and card padding, the space between the cards, and the gaps between at most 12 rows. */
private val SIDE_FIXED_HEIGHT = 16.dp + 40.dp + 8.dp + CELL_GAP * 10

private fun LazyListScope.sideCards(state: RadioState, vm: MainControlViewModel, columns: Int, cell: Dp) {
    item(key = "mode") {
        GridCard {
            val modes = RadioMode.entries.map { Cell(it.label, state.mode == it) { vm.setMode(it, state.filter) } }
            (modes + Cell("DATA", state.dataMode) { vm.setDataMode(!state.dataMode) })
                .chunked(columns).forEach { CellRow(it, cell, columns) }
            CellRow((1..3).map { Cell("FIL$it", state.filter == it) { vm.setMode(state.mode, it) } }, cell)
            CellRow(
                listOf(
                    Cell("VFO A", state.activeVfo == 0) { vm.selectVfo(0) },
                    Cell("VFO B", state.activeVfo == 1) { vm.selectVfo(1) },
                    Cell("SPLIT", state.splitOn) { vm.setSplit(!state.splitOn) },
                ),
                cell,
            )
            CellRow(listOf(Cell("A=B", onClick = vm::equalizeVfo), Cell("A<>B", onClick = vm::swapVfo)), cell)
        }
    }
    item(key = "functions") {
        GridCard {
            fun toggle(label: String, on: Boolean, type: FunctionType) =
                Cell(label, on) { vm.setFunction(type, if (on) 0 else 1) }
            listOf(
                toggle("NB", state.nbOn, FunctionType.NB),
                toggle("NR", state.nrOn, FunctionType.NR),
                toggle("NOTCH", state.notchOn, FunctionType.NOTCH),
                toggle("COMP", state.compOn, FunctionType.COMP),
                toggle("VOX", state.voxOn, FunctionType.VOX),
                toggle("MON", state.monitorOn, FunctionType.MONITOR),
                toggle("BK-IN", state.bkInOn, FunctionType.BK_IN),
                Cell("ATT", state.attOn) { vm.setAttenuator(!state.attOn) },
            ).chunked(columns).forEach { CellRow(it, cell, columns) }
            fun choice(label: String, type: FunctionType, current: Int, options: List<Pair<String, Int>>) =
                listOf(Cell(label, onClick = null)) +
                    options.map { (text, value) -> Cell(text, current == value) { vm.setFunction(type, value) } }
            CellRow(choice("PRE", FunctionType.PREAMP, state.preamp, listOf("OFF" to 0, "1" to 1, "2" to 2)), cell)
            CellRow(choice("AGC", FunctionType.AGC, state.agcSpeed, listOf("FAST" to 1, "MID" to 2, "SLOW" to 3)), cell)
        }
    }
}

@Composable
private fun GridCard(content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(CELL_GAP)) { content() }
}

/** Equal-width buttons; a short row is padded to [columns] so it lines up with the ones above. */
@Composable
private fun CellRow(cells: List<Cell>, height: Dp, columns: Int = cells.size) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        cells.forEach { CellButton(it, Modifier.weight(1f).height(height)) }
        repeat(columns - cells.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun CellButton(cell: Cell, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val onClick = cell.onClick
    Box(
        modifier = if (onClick == null) modifier else modifier
            .clip(shape)
            .background(if (cell.selected) colors.primary else colors.secondaryContainer)
            .semantics { selected = cell.selected }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            cell.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (cell.selected) FontWeight.Bold else null,
            color = when {
                onClick == null -> colors.onSurfaceVariant
                cell.selected -> colors.onPrimary
                else -> colors.onSecondaryContainer
            },
            maxLines = 1,
            softWrap = false,
        )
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
    onPtt: (Boolean) -> Unit,
    onTune: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(172.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioLevel("MIC", txLevel)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val half = Modifier.weight(1f).height(52.dp)
                    val padding = PaddingValues(0.dp)
                    OutlinedButton(
                        onClick = onTune,
                        enabled = enabled && !radioState.pttOn && !radioState.tuning,
                        modifier = half,
                        contentPadding = padding,
                    ) {
                        if (radioState.tuning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("TUNE", maxLines = 1)
                    }
                    if (muted) {
                        Button(
                            onClick = onToggleMute,
                            modifier = half,
                            colors = ButtonDefaults.buttonColors(StatusColors.Bad, Color.White),
                            contentPadding = padding,
                        ) { Text("MUTED", maxLines = 1) }
                    } else {
                        OutlinedButton(onClick = onToggleMute, modifier = half, contentPadding = padding) {
                            Text("MUTE", maxLines = 1)
                        }
                    }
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
