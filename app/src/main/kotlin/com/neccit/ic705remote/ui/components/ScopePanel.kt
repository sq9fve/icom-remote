package com.neccit.ic705remote.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import com.neccit.ic705remote.civ.ScopeFrame
import com.neccit.ic705remote.civ.ScopeMode
import com.neccit.ic705remote.ui.theme.StatusColors
import com.neccit.ic705remote.viewmodel.MainControlViewModel
import kotlinx.coroutines.flow.filterNotNull
import java.util.Locale

private const val WATERFALL_ROWS = 200
private const val TAP_ROUNDING_HZ = 100L
private val SPANS_HZ = listOf(2_500L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L, 250_000L, 500_000L)
private val ScopeBackground = Color(0xFF07070F)

/** Sweep history. Kept outside the panel, so scrolling the panel off screen doesn't clear it. */
class ScopeState internal constructor() {
    internal val waterfall = Waterfall()
    internal var frame by mutableStateOf<ScopeFrame?>(null)
    internal var generation by mutableIntStateOf(0)
    internal var mode by mutableStateOf(ScopeMode.CENTER) // the radio doesn't report it
}

/** Streams sweeps while [active]; they use a lot of bandwidth, so only when they are shown. */
@Composable
fun rememberScopeState(viewModel: MainControlViewModel, active: Boolean): ScopeState {
    val state = remember { ScopeState() }
    if (active) {
        DisposableEffect(Unit) {
            viewModel.startScope()
            onDispose { viewModel.stopScope() }
        }
        LaunchedEffect(Unit) {
            viewModel.scope.filterNotNull().collect {
                state.waterfall.add(it)
                state.frame = it
                state.generation++
            }
        }
    }
    return state
}

/** Spectrum and waterfall with mode and span selectors. */
@Composable
fun ScopePanel(state: ScopeState, connected: Boolean, tunedHz: Long, viewModel: MainControlViewModel, modifier: Modifier = Modifier) {
    val frame = state.frame
    Column(modifier) {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownButton(state.mode.label, ScopeMode.entries, state.mode, { it.label }) {
                state.mode = it
                viewModel.setScopeMode(it)
            }
            if (state.mode == ScopeMode.CENTER) {
                val span = frame?.let { (it.endHz - it.startHz) / 2 }
                DropdownButton("Span ${span?.let(::spanLabel).orEmpty()}", SPANS_HZ, span, ::spanLabel, onSelect = viewModel::setScopeSpan)
            }
        }
        Box(Modifier.weight(1f)) {
            if (!connected || frame == null) EmptyState(
                title = if (connected) "Waiting for scope data" else "Not connected",
                hint = if (connected) "The radio hasn't sent any spectrum yet." else "Connect to a radio to see its spectrum.",
            ) else ScopeView(frame, state.generation, state.waterfall, tunedHz, viewModel::setFrequency)
        }
    }
}

private fun spanLabel(hz: Long) = if (hz % 1000 == 0L) "±${hz / 1000} kHz" else "±${hz / 1000.0} kHz"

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
    val redOnly = StatusColors.redOnly
    val labelColor = if (redOnly) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    val markerColor = if (redOnly) lineColor else Color.Yellow
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
    val path = remember { Path() }
    val startHz = frame.startHz
    val endHz = frame.endHz

    Box(Modifier.fillMaxSize().background(if (redOnly) Color.Black else ScopeBackground)) {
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

            with(waterfall) { draw(top = scopeHeight + axisHeight, if (redOnly) RedOnlyFilter else null) }

            if (tunedHz in startHz..endHz) {
                val x = size.width * (tunedHz - startHz) / (endHz - startHz)
                drawLine(markerColor.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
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

/** Turns the waterfall's rainbow into brightness of red. */
private val RedOnlyFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.7f, 0.5f, 0.25f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
)

private fun amplitude(b: Byte) = (b.toInt() and 0xFF).coerceAtMost(ScopeFrame.MAX_AMPLITUDE)

/**
 * Ring buffer of sweeps in one bitmap. Each sweep writes a single row and drawing takes two image
 * blits, instead of one rectangle per pixel.
 */
internal class Waterfall {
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

    fun DrawScope.draw(top: Float, colorFilter: ColorFilter?) {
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
            colorFilter = colorFilter,
            filterQuality = FilterQuality.None,
        )
        if (newest > 0) drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, newest),
            dstOffset = IntOffset(0, top.toInt() + split),
            dstSize = IntSize(width, height.toInt() - split),
            colorFilter = colorFilter,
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
