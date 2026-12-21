package com.neccit.ic705remote.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.civ.ScopeFrame
import com.neccit.ic705remote.civ.ScopeMode
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.components.DialKnob
import com.neccit.ic705remote.ui.components.EmptyState
import com.neccit.ic705remote.ui.components.TuningStep
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import kotlinx.coroutines.flow.filterNotNull
import java.util.Locale

private const val WATERFALL_ROWS = 200
private const val TAP_ROUNDING_HZ = 100L
private val SPANS_HZ = listOf(2_500L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L, 250_000L, 500_000L)
private val ScopeBackground = Color(0xFF07070F)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpectrumScreen(onBack: () -> Unit, viewModel: MainControlViewModel = hiltViewModel()) {
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val connected = sessionState is SessionState.Streaming

    // Sweeps use a lot of bandwidth, so the radio sends them only while this screen is open.
    DisposableEffect(connected) {
        if (connected) viewModel.startScope()
        onDispose { viewModel.stopScope() }
    }

    val waterfall = remember { Waterfall() }
    var frame by remember { mutableStateOf<ScopeFrame?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        viewModel.scope.filterNotNull().collect {
            waterfall.add(it)
            frame = it
            generation++
        }
    }

    // Selections are remembered locally: the radio doesn't report them.
    var mode by remember { mutableStateOf(ScopeMode.CENTER) }
    val span = frame?.takeIf { mode == ScopeMode.CENTER }?.let { (it.endHz - it.startHz) / 2 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(formatFrequency(radioState.frequencyHz), fontFamily = FontFamily.Monospace) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            ChipRow {
                ScopeMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m; viewModel.setScopeMode(m) },
                        label = { Text(m.label) },
                    )
                }
            }
            if (mode == ScopeMode.CENTER) ChipRow {
                SPANS_HZ.forEach { s ->
                    FilterChip(
                        selected = span == s,
                        onClick = { viewModel.setScopeSpan(s) },
                        label = { Text(if (s % 1000 == 0L) "±${s / 1000}k" else "±${s / 1000.0}k") },
                    )
                }
            }
            val current = frame
            Box(Modifier.weight(1f)) {
                if (!connected || current == null) EmptyState(
                    title = if (connected) "Waiting for scope data" else "Not connected",
                    hint = if (connected) "The radio must have its scope data output available over the network."
                    else "Connect to a radio to see its spectrum.",
                ) else ScopeView(current, generation, waterfall, radioState.frequencyHz, viewModel::setFrequency)
            }
            TuningBar(viewModel::tuneBy)
        }
    }
}

/** Below the waterfall rather than over it, so it never covers a signal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TuningBar(onTuneBy: (Long) -> Unit) {
    var step by rememberSaveable { mutableStateOf(TuningStep.HZ100) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TuningStep.entries.forEach { s ->
                FilterChip(selected = s == step, onClick = { step = s }, label = { Text(s.label) })
            }
        }
        DialKnob(onSteps = { onTuneBy(it * step.hz) }, modifier = Modifier.size(128.dp))
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
) { content() }

@Composable
private fun ScopeView(
    frame: ScopeFrame,
    generation: Int,
    waterfall: Waterfall,
    tunedHz: Long,
    onTune: (Long) -> Unit,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = remember { TextStyle(color = Color.LightGray, fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
    val path = remember { Path() }
    val startHz = frame.startHz
    val endHz = frame.endHz

    Box(Modifier.fillMaxSize().background(ScopeBackground)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(startHz, endHz) {
                    detectTapGestures { tap ->
                        val hz = startHz + (tap.x / size.width * (endHz - startHz)).toLong()
                        onTune((hz + TAP_ROUNDING_HZ / 2) / TAP_ROUNDING_HZ * TAP_ROUNDING_HZ)
                    }
                }
                .semantics { contentDescription = "Spectrum and waterfall, tap to tune" },
        ) {
            generation // read here, so each sweep redraws although the bitmap object stays the same
            val scopeHeight = size.height * 0.35f
            val axisHeight = 18.dp.toPx()

            drawSpectrum(frame.amplitudes, path, scopeHeight, lineColor)

            for (i in 0..4) {
                val x = size.width * i / 4
                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(x, 0f), Offset(x, scopeHeight), 1f)
                val khz = (startHz + (endHz - startHz) * i / 4) / 1000.0
                val label = textMeasurer.measure(String.format(Locale.ROOT, "%.1f", khz), labelStyle)
                val left = (x - label.size.width / 2f).coerceIn(0f, size.width - label.size.width)
                drawText(label, topLeft = Offset(left, scopeHeight + (axisHeight - label.size.height) / 2))
            }

            with(waterfall) { draw(top = scopeHeight + axisHeight) }

            if (tunedHz in startHz..endHz) {
                val x = size.width * (tunedHz - startHz) / (endHz - startHz)
                drawLine(Color.Yellow.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
        }
    }
}

private fun DrawScope.drawSpectrum(data: ByteArray, path: Path, height: Float, color: Color) {
    path.rewind()
    path.moveTo(0f, height)
    val dx = size.width / (data.size - 1).coerceAtLeast(1)
    data.forEachIndexed { i, a -> path.lineTo(i * dx, height * (1f - amplitude(a) / ScopeFrame.MAX_AMPLITUDE.toFloat())) }
    path.lineTo(size.width, height)
    path.close()
    drawPath(path, color.copy(alpha = 0.25f))
    drawPath(path, color, style = Stroke(1.dp.toPx()))
}

private fun amplitude(b: Byte) = (b.toInt() and 0xFF).coerceAtMost(ScopeFrame.MAX_AMPLITUDE)

/**
 * Ring buffer of sweeps in one bitmap. Each sweep writes a single row and drawing takes two image
 * blits, instead of one rectangle per pixel.
 */
private class Waterfall {
    private var bitmap: Bitmap? = null
    private var row = IntArray(0)
    private var newest = 0
    private var spanHz = 0L

    fun add(frame: ScopeFrame) {
        val bins = frame.amplitudes.size
        val span = frame.endHz - frame.startHz
        var bmp = bitmap
        if (bmp == null || bmp.width != bins || span != spanHz) { // old rows would be on another scale
            bmp = Bitmap.createBitmap(bins, WATERFALL_ROWS, Bitmap.Config.ARGB_8888)
            bitmap = bmp
            row = IntArray(bins)
            spanHz = span
        }
        for (i in 0 until bins) row[i] = PALETTE[amplitude(frame.amplitudes[i])]
        newest = (newest + WATERFALL_ROWS - 1) % WATERFALL_ROWS
        bmp!!.setPixels(row, 0, bins, 0, newest, bins, 1)
    }

    fun DrawScope.draw(top: Float) {
        val image = bitmap?.asImageBitmap() ?: return
        val height = size.height - top
        val width = size.width.toInt()
        val split = (height * (WATERFALL_ROWS - newest) / WATERFALL_ROWS).toInt()
        drawImage(
            image,
            srcOffset = IntOffset(0, newest),
            srcSize = IntSize(image.width, WATERFALL_ROWS - newest),
            dstOffset = IntOffset(0, top.toInt()),
            dstSize = IntSize(width, split),
            filterQuality = FilterQuality.None,
        )
        if (newest > 0) drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, newest),
            dstOffset = IntOffset(0, top.toInt() + split),
            dstSize = IntSize(width, height.toInt() - split),
            filterQuality = FilterQuality.None,
        )
    }

    private companion object {
        /** Black, blue, green, yellow, red. */
        val PALETTE = IntArray(ScopeFrame.MAX_AMPLITUDE + 1) { i ->
            val t = i * 4f / ScopeFrame.MAX_AMPLITUDE
            when {
                t < 1f -> Color(0f, 0f, t)
                t < 2f -> Color(0f, t - 1f, 2f - t)
                t < 3f -> Color(t - 2f, 1f, 0f)
                else -> Color(1f, 4f - t, 0f)
            }.toArgb()
        }
    }
}
