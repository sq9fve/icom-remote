package com.neccit.ic705remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class TuningStep(val hz: Long, val label: String) {
    HZ10(10, "10 Hz"), HZ100(100, "100 Hz"), KHZ1(1_000, "1 kHz"),
    KHZ10(10_000, "10 kHz"), KHZ100(100_000, "100 kHz"), MHZ1(1_000_000, "1 MHz")
}

@Composable
fun DialKnob(onSteps: (Int) -> Unit, modifier: Modifier = Modifier) {
    val currentOnSteps by rememberUpdatedState(onSteps)
    var indicatorDeg by remember { mutableFloatStateOf(-90f) }
    val knobColor = MaterialTheme.colorScheme.primaryContainer
    val rimColor = MaterialTheme.colorScheme.outline
    val dotColor = MaterialTheme.colorScheme.onPrimaryContainer

    Canvas(
        modifier = modifier
            .size(88.dp)
            .pointerInput(Unit) {
                var lastAngle = 0f
                var pendingDeg = 0f
                fun angleOf(p: Offset) =
                    atan2(p.y - size.height / 2f, p.x - size.width / 2f) * (180f / PI.toFloat())
                detectDragGestures(
                    onDragStart = { lastAngle = angleOf(it); pendingDeg = 0f },
                    onDrag = { change, _ ->
                        change.consume()
                        val angle = angleOf(change.position)
                        val delta = ((angle - lastAngle + 540f) % 360f) - 180f // shortest way round
                        lastAngle = angle
                        pendingDeg += delta
                        indicatorDeg += delta
                        val steps = (pendingDeg / DEGREES_PER_STEP).toInt()
                        if (steps != 0) {
                            currentOnSteps(steps)
                            pendingDeg -= steps * DEGREES_PER_STEP
                        }
                    },
                )
            }
            .semantics { contentDescription = "Tuning dial, rotate to tune" },
    ) {
        val r = size.minDimension / 2f
        fun at(deg: Float, radius: Float): Offset {
            val rad = deg * (PI.toFloat() / 180f)
            return Offset(center.x + radius * cos(rad), center.y + radius * sin(rad))
        }
        for (i in 0 until 36) {
            drawLine(
                color = rimColor,
                start = at(i * 10f, r * 0.84f),
                end = at(i * 10f, r * 0.97f),
                strokeWidth = (if (i % 3 == 0) 1.5.dp else 0.75.dp).toPx(),
            )
        }
        drawCircle(color = knobColor, radius = r * 0.78f)
        drawCircle(color = rimColor, radius = r * 0.78f, style = Stroke(1.dp.toPx()))
        drawCircle(color = dotColor, radius = 5.dp.toPx(), center = at(indicatorDeg, r * 0.55f))
    }
}

private const val DEGREES_PER_STEP = 5f
