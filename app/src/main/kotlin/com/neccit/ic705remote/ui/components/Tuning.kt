package com.neccit.ic705remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class TuningStep(val hz: Long, val label: String) {
    HZ10(10, "10 Hz"), HZ100(100, "100 Hz"), KHZ1(1_000, "1 kHz"),
    KHZ10(10_000, "10 kHz"), KHZ100(100_000, "100 kHz"), MHZ1(1_000_000, "1 MHz")
}

private const val DEGREES_PER_STEP = 5f
private const val TICKS = 60
private const val LIT_DEGREES = 50f

/** Tuning dial with its step selector underneath. */
@Composable
fun TuningKnob(onTuneBy: (Long) -> Unit, size: Dp, modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableStateOf(TuningStep.KHZ1) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        DialKnob(onSteps = { onTuneBy(it * step.hz) }, size = size)
        DropdownButton("Step ${step.label}", TuningStep.entries, step, { it.label }) { step = it }
    }
}

@Composable
private fun DialKnob(onSteps: (Int) -> Unit, size: Dp) {
    val currentOnSteps by rememberUpdatedState(onSteps)
    var angle by remember { mutableFloatStateOf(-90f) }
    val accent = MaterialTheme.colorScheme.primary
    val unlit = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        Modifier
            .size(size)
            .pointerInput(Unit) {
                var lastAngle = 0f
                var pendingDeg = 0f
                fun angleOf(p: Offset) =
                    atan2(p.y - this.size.height / 2f, p.x - this.size.width / 2f) * (180f / PI.toFloat())
                detectDragGestures(
                    onDragStart = { lastAngle = angleOf(it); pendingDeg = 0f },
                    onDrag = { change, _ ->
                        change.consume()
                        val now = angleOf(change.position)
                        val delta = shortestTurn(now - lastAngle)
                        lastAngle = now
                        pendingDeg += delta
                        angle += delta
                        val steps = (pendingDeg / DEGREES_PER_STEP).toInt()
                        if (steps != 0) {
                            currentOnSteps(steps)
                            pendingDeg -= steps * DEGREES_PER_STEP
                        }
                    },
                )
            }
            .semantics { contentDescription = "Tuning dial, rotate to tune" },
    ) { drawKnob(angle, accent, unlit) }
}

private fun shortestTurn(deg: Float): Float = ((deg % 360f) + 540f) % 360f - 180f

/** A machined metal knob: LED ring, knurled rim, brushed face and a finger dimple that turns. */
private fun DrawScope.drawKnob(angle: Float, accent: Color, unlit: Color) {
    val r = size.minDimension / 2f
    fun at(deg: Float, radius: Float): Offset {
        val rad = deg * (PI.toFloat() / 180f)
        return Offset(center.x + radius * cos(rad), center.y + radius * sin(rad))
    }

    // LED ring: brightest at the pointer, fading to both sides
    for (i in 0 until TICKS) {
        val deg = i * 360f / TICKS
        val glow = (1f - abs(shortestTurn(deg - angle)) / LIT_DEGREES).coerceIn(0f, 1f)
        drawLine(
            lerp(unlit, accent, glow),
            at(deg, r * 0.90f), at(deg, r * 0.985f),
            strokeWidth = r * 0.028f,
            cap = StrokeCap.Round,
        )
    }

    // Shadow and rim, lit from above
    drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.85f, center + Offset(0f, r * 0.025f))
    drawCircle(
        Brush.verticalGradient(listOf(Color(0xFF6B756E), Color(0xFF141A16)), center.y - r * 0.83f, center.y + r * 0.83f),
        r * 0.83f,
    )
    // Knurling turns with the knob
    for (i in 0 until 90) {
        val deg = i * 4f + angle
        drawLine(Color.Black.copy(alpha = 0.5f), at(deg, r * 0.755f), at(deg, r * 0.825f), r * 0.014f)
    }

    // Brushed face: reflections stay put while the knob turns, like on real metal
    val dark = Color(0xFF1C2420)
    val light = Color(0xFF56615A)
    drawCircle(
        Brush.sweepGradient(listOf(dark, light, dark, dark, light, dark, dark, light, dark), center),
        r * 0.74f,
    )
    drawCircle(Color.White.copy(alpha = 0.18f), r * 0.74f, style = Stroke(r * 0.01f))
    for (ring in 1..5) drawCircle(Color.Black.copy(alpha = 0.10f), r * 0.12f * ring, style = Stroke(r * 0.006f))

    // Pointer mark and finger dimple
    drawLine(accent, at(angle, r * 0.64f), at(angle, r * 0.72f), r * 0.03f, StrokeCap.Round)
    val dimple = at(angle, r * 0.45f)
    val dimpleR = r * 0.16f
    drawCircle(
        Brush.verticalGradient(listOf(Color(0xFF070A08), Color(0xFF3B453E)), dimple.y - dimpleR, dimple.y + dimpleR),
        dimpleR, dimple,
    )
    drawCircle(accent.copy(alpha = 0.55f), dimpleR, dimple, style = Stroke(r * 0.012f))
}
