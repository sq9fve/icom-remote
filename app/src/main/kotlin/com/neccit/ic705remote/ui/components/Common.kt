package com.neccit.ic705remote.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.util.Locale

/** 14074500 -> "14.074.500", as on the radio's display. */
fun formatFrequency(hz: Long): String =
    String.format(Locale.ROOT, "%d.%03d.%03d", hz / 1_000_000, hz / 1_000 % 1_000, hz % 1_000)

/** 14074500 -> "14074.5", the inverse of [parseKhz]. */
fun formatKhz(hz: Long): String = BigDecimal(hz).movePointLeft(3).stripTrailingZeros().toPlainString()

/** Accepts a decimal comma or point; null if not a frequency in [rangeHz]. */
fun parseKhz(text: String, rangeHz: LongRange): Long? =
    text.trim().replace(',', '.').toBigDecimalOrNull()?.movePointRight(3)
        ?.takeIf { it >= BigDecimal(rangeHz.first) && it <= BigDecimal(rangeHz.last) }?.toLong()

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, title: String? = null, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Animated bar for a 0..1 [value]. Animates in the draw phase only, without recomposition. */
@Composable
fun LevelBar(value: Float, color: Color, modifier: Modifier = Modifier, thickness: Dp = 8.dp) {
    val animated = animateFloatAsState(value.coerceIn(0f, 1f), tween(120), label = "level")
    val track = MaterialTheme.colorScheme.outlineVariant // must stand out from the card
    Box(
        modifier
            .fillMaxWidth()
            .height(thickness)
            .drawBehind {
                val corner = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = corner)
                if (animated.value > 0.005f) {
                    drawRoundRect(color, size = Size(size.width * animated.value, size.height), cornerRadius = corner)
                }
            }
    )
}

/** Button showing the current choice; opens a menu with all [options]. */
@Composable
fun <T> DropdownButton(
    text: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    shape: Shape = ButtonDefaults.outlinedShape,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // propagateMinConstraints: the button fills whatever width the caller asks for
    Box(modifier, propagateMinConstraints = true) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = shape,
            contentPadding = PaddingValues(start = 14.dp, end = 6.dp),
        ) {
            Text(text, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label(option),
                            color = if (option == selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                            fontWeight = if (option == selected) FontWeight.Bold else null,
                        )
                    },
                    onClick = { expanded = false; onSelect(option) },
                )
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SnackbarMessage(message: String, host: SnackbarHostState, onShown: () -> Unit) {
    LaunchedEffect(message) {
        if (message.isNotEmpty()) {
            host.showSnackbar(message)
            onShown()
        }
    }
}
