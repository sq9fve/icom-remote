package com.neccit.ic705remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil

enum class TuningStep(val hz: Long, val label: String) {
    HZ10(10, "10 Hz"), HZ100(100, "100 Hz"), KHZ1(1_000, "1 kHz"),
    KHZ10(10_000, "10 kHz"), KHZ100(100_000, "100 kHz"), MHZ1(1_000_000, "1 MHz")
}

private val TICK_SPACING = 9.dp
private const val TICKS_PER_MAJOR = 5
private val RULER_CORNER = 10.dp

/** Vertical tuning ruler with its step selector on top. Needs a bounded height. */
@Composable
fun TuningRuler(onTuneBy: (Long) -> Unit, modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableStateOf(TuningStep.KHZ1) }
    Column(modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        DropdownButton(
            step.label, TuningStep.entries, step, { it.label },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(RULER_CORNER),
        ) { step = it }
        Ruler(onSteps = { onTuneBy(it * step.hz) }, Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp))
    }
}

/**
 * An endless tape that follows the finger: up raises the frequency, down lowers it, one step per
 * tick. Tapping the + or - end moves a single step.
 */
@Composable
private fun Ruler(onSteps: (Int) -> Unit, modifier: Modifier) {
    val currentOnSteps by rememberUpdatedState(onSteps)
    var tapePx by remember { mutableFloatStateOf(0f) }
    val colors = MaterialTheme.colorScheme

    Canvas(
        modifier
            .pointerInput(Unit) {
                val spacing = TICK_SPACING.toPx()
                var pending = 0f
                detectVerticalDragGestures(onDragStart = { pending = 0f }) { change, dy ->
                    change.consume()
                    tapePx = (tapePx + dy) % (spacing * TICKS_PER_MAJOR)
                    pending -= dy
                    val steps = (pending / spacing).toInt()
                    if (steps != 0) {
                        pending -= steps * spacing
                        currentOnSteps(steps)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    when {
                        tap.y < size.height * 0.3f -> currentOnSteps(1)
                        tap.y > size.height * 0.7f -> currentOnSteps(-1)
                    }
                }
            }
            .semantics {
                contentDescription = "Tuning ruler, drag up or down to tune"
                customActions = listOf(
                    CustomAccessibilityAction("Tune up") { currentOnSteps(1); true },
                    CustomAccessibilityAction("Tune down") { currentOnSteps(-1); true },
                )
            },
    ) {
        val corner = CornerRadius(RULER_CORNER.toPx())
        drawRoundRect(colors.surfaceContainerLowest, cornerRadius = corner)
        drawRoundRect(colors.outline, cornerRadius = corner, style = Stroke(1.dp.toPx()))

        val spacing = TICK_SPACING.toPx()
        val sign = 9.dp.toPx() // half the size of the + and - signs
        val signY = 18.dp.toPx()
        val from = signY + sign + 4.dp.toPx()
        val to = size.height - from
        val middle = size.height / 2
        val n = ceil(middle / spacing).toInt() + TICKS_PER_MAJOR
        for (i in -n..n) {
            val y = middle + i * spacing + tapePx
            if (y < from || y > to) continue
            val major = i % TICKS_PER_MAJOR == 0
            val length = size.width * if (major) 0.34f else 0.2f
            val fade = 1f - 0.75f * abs(y - middle) / (to - middle) // like a drum turning away
            val color = (if (major) colors.primary else colors.onSurfaceVariant).copy(alpha = fade)
            val stroke = (if (major) 2.5.dp else 1.5.dp).toPx()
            drawLine(color, Offset(size.width * 0.08f, y), Offset(size.width * 0.08f + length, y), stroke, StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.92f - length, y), Offset(size.width * 0.92f, y), stroke, StrokeCap.Round)
        }

        // Fixed pointer
        drawLine(colors.error, Offset(size.width * 0.04f, middle), Offset(size.width * 0.96f, middle), 2.dp.toPx())

        val x = size.width / 2
        val bold = 3.5.dp.toPx()
        drawLine(colors.primary, Offset(x - sign, signY), Offset(x + sign, signY), bold, StrokeCap.Round)
        drawLine(colors.primary, Offset(x, signY - sign), Offset(x, signY + sign), bold, StrokeCap.Round)
        drawLine(colors.primary, Offset(x - sign, size.height - signY), Offset(x + sign, size.height - signY), bold, StrokeCap.Round)
    }
}
