package com.neccit.ic705remote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private const val WATERFALL_ROWS = 80
private const val SPECTRUM_BINS = 475

private enum class ScopeMode { CENTER, FIXED, SCROLL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpectrumScreen(
    onBack: () -> Unit,
    viewModel: MainControlViewModel = hiltViewModel(),
) {
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()

    // Fake scope data until real scope stream is available from CI-V 0x27
    var spectrumData by remember { mutableStateOf(FloatArray(SPECTRUM_BINS) { 0f }) }
    val waterfallHistory = remember { ArrayDeque<FloatArray>() }

    var scopeMode by remember { mutableStateOf(ScopeMode.CENTER) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetHz by remember { mutableLongStateOf(0L) }
    var cursorHz by remember { mutableLongStateOf(radioState.frequencyHz) }
    var showCursor by remember { mutableStateOf(false) }

    // Simulate receiving scope data; in a real implementation this would collect
    // from civController.scopeData flow once CI-V 0x27 streaming is active.
    LaunchedEffect(Unit) {
        viewModel.startScopeStream()
        while (true) {
            delay(100)
            // Generate synthetic noise floor + signal peak for visualization
            val centerBin = SPECTRUM_BINS / 2
            val newData = FloatArray(SPECTRUM_BINS) { bin ->
                val noise = (-110f + (Math.random() * 10).toFloat())
                val dist = abs(bin - centerBin).toFloat()
                val signal = if (dist < 3) -60f + (3 - dist) * 8f else noise
                signal.coerceAtLeast(-120f)
            }
            spectrumData = newData
            waterfallHistory.addFirst(newData.copyOf())
            if (waterfallHistory.size > WATERFALL_ROWS) {
                waterfallHistory.removeLast()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Spectrum — ${radioState.frequencyHz / 1_000.0} kHz")
                },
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
        ) {
            // Mode selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScopeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = scopeMode == mode,
                        onClick = { scopeMode = mode },
                        label = { Text(mode.name) },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .semantics { contentDescription = "${mode.name} scope mode" }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "Zoom: ${"%.1f".format(zoomScale)}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))

            // Spectrum + Waterfall canvas area
            val spectrumColor = MaterialTheme.colorScheme.primary
            val waterfallBg = Color(0xFF0D0D1A)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(waterfallBg)
                    .pointerInput(zoomScale) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            zoomScale = (zoomScale * zoom).coerceIn(0.5f, 8f)
                            val panHz = (-pan.x / size.width * (200_000L / zoomScale)).roundToInt()
                            panOffsetHz += panHz
                        }
                    }
                    .pointerInput(radioState.frequencyHz) {
                        detectTapGestures { tapOffset ->
                            // Tap to tune: map tap X to frequency offset
                            val binWidth = size.width.toFloat() / SPECTRUM_BINS
                            val tapBin = (tapOffset.x / binWidth).toInt().coerceIn(0, SPECTRUM_BINS - 1)
                            val centerBin = SPECTRUM_BINS / 2
                            val hzPerBin = (200_000L / zoomScale.toLong()).coerceAtLeast(1)
                            val deltaHz = (tapBin - centerBin) * hzPerBin
                            val tuneHz = radioState.frequencyHz + deltaHz + panOffsetHz
                            cursorHz = tuneHz.coerceAtLeast(100_000L)
                            showCursor = true
                            viewModel.setFrequency(cursorHz)
                            viewModel.rememberFrequencyForBand(cursorHz)
                        }
                    }
                    .semantics { contentDescription = "Spectrum and waterfall display. Pinch to zoom, drag to pan, tap to tune." }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val spectrumH = h * 0.33f
                    val waterfallH = h - spectrumH

                    drawRect(color = Color(0xFF0D0D1A), size = size)

                    // Draw spectrum line
                    drawSpectrumLine(spectrumData, w, spectrumH, spectrumColor)

                    // Draw waterfall below
                    drawWaterfall(waterfallHistory, w, spectrumH, waterfallH)

                    // Draw cursor line at center
                    val centerX = w / 2f
                    drawLine(
                        color = Color.Yellow.copy(alpha = 0.7f),
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, h),
                        strokeWidth = 1f
                    )
                    if (showCursor) {
                        drawLine(
                            color = Color.Cyan.copy(alpha = 0.6f),
                            start = Offset(centerX, 0f),
                            end = Offset(centerX, spectrumH),
                            strokeWidth = 2f
                        )
                    }

                    // Frequency axis labels
                    val freqCenter = radioState.frequencyHz + panOffsetHz
                    val hzPerBin = (100_000L / zoomScale).roundToInt().coerceAtLeast(100)
                    val labelCount = 5
                    repeat(labelCount + 1) { i ->
                        val fraction = i.toFloat() / labelCount
                        val x = w * fraction
                        val binOffset = ((fraction - 0.5f) * SPECTRUM_BINS).roundToInt()
                        val labelHz = freqCenter + binOffset * hzPerBin
                        drawLine(
                            color = Color.Gray.copy(alpha = 0.4f),
                            start = Offset(x, spectrumH - 8),
                            end = Offset(x, spectrumH),
                            strokeWidth = 1f
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSpectrumLine(
    data: FloatArray,
    width: Float,
    height: Float,
    color: Color,
) {
    if (data.isEmpty()) return
    val minDb = -120f
    val maxDb = -40f
    val path = Path()
    val binWidth = width / data.size

    data.forEachIndexed { i, db ->
        val norm = ((db - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
        val x = i * binWidth
        val y = height - norm * height
        if (i == 0) path.moveTo(x, y)
        else path.lineTo(x, y)
    }

    // Close path to bottom
    path.lineTo(width, height)
    path.lineTo(0f, height)
    path.close()

    drawPath(
        path = path,
        color = color.copy(alpha = 0.3f),
    )
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 1.5f)
    )
}

private fun DrawScope.drawWaterfall(
    history: ArrayDeque<FloatArray>,
    width: Float,
    yOffset: Float,
    height: Float,
) {
    if (history.isEmpty()) return
    val rowHeight = height / WATERFALL_ROWS
    val binWidth = width / SPECTRUM_BINS

    history.forEachIndexed { rowIdx, rowData ->
        val y = yOffset + rowIdx * rowHeight
        rowData.forEachIndexed { binIdx, db ->
            val norm = ((db + 120f) / 80f).coerceIn(0f, 1f)
            val waterfallColor = waterfallColor(norm)
            drawRect(
                color = waterfallColor,
                topLeft = Offset(binIdx * binWidth, y),
                size = Size(binWidth + 0.5f, rowHeight + 0.5f)
            )
        }
    }
}

private fun waterfallColor(intensity: Float): Color {
    return when {
        intensity < 0.25f -> Color(
            red = 0f,
            green = 0f,
            blue = intensity * 4f,
            alpha = 1f
        )
        intensity < 0.5f -> Color(
            red = 0f,
            green = (intensity - 0.25f) * 4f,
            blue = 1f - (intensity - 0.25f) * 4f,
            alpha = 1f
        )
        intensity < 0.75f -> Color(
            red = (intensity - 0.5f) * 4f,
            green = 1f,
            blue = 0f,
            alpha = 1f
        )
        else -> Color(
            red = 1f,
            green = 1f - (intensity - 0.75f) * 4f,
            blue = 0f,
            alpha = 1f
        )
    }
}
