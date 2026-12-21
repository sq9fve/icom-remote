package com.neccit.ic705remote.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.data.db.entity.QsoLog
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.components.ConfirmDialog
import com.neccit.ic705remote.ui.components.EmptyState
import com.neccit.ic705remote.ui.components.SnackbarMessage
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.viewmodel.LogViewModel
import com.neccit.ic705remote.viewmodel.isOpen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val UTC_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(onBack: () -> Unit, viewModel: LogViewModel = hiltViewModel()) {
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessage(message, snackbar, viewModel::clearMessage)

    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<QsoLog?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(viewModel::exportAdif) }

    val list = logs
    val openQso = list?.firstOrNull()?.takeIf { it.isOpen }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QSO log") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(
                        onClick = { exportLauncher.launch("ic705-${LocalDate.now()}.adi") },
                        enabled = !list.isNullOrEmpty(),
                    ) { Icon(Icons.Default.FileDownload, "Export ADIF") }
                },
            )
        },
        floatingActionButton = {
            if (openQso != null) {
                ExtendedFloatingActionButton(
                    onClick = { editingId = openQso.id },
                    icon = { Icon(Icons.Default.Check, contentDescription = null) },
                    text = { Text("Finish QSO") },
                )
            } else {
                ExtendedFloatingActionButton(
                    onClick = viewModel::startQso,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Start QSO") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyState(
                "No QSOs yet",
                "Starting one saves the time, frequency and mode from the radio.",
                Modifier.padding(innerPadding),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(list, key = { it.id }) { log ->
                    QsoItem(log, onClick = { editingId = log.id }, onDelete = { deleting = log })
                }
            }
        }
    }

    list?.firstOrNull { it.id == editingId }?.let { log ->
        QsoSheet(
            log = log,
            onDismiss = { editingId = null },
            onSave = { viewModel.saveQso(it); editingId = null },
        )
    }
    deleting?.let { log ->
        ConfirmDialog(
            title = "Delete this QSO?",
            text = "${log.callsign.ifEmpty { "Unfinished QSO" }}, ${UTC_TIME.format(Instant.ofEpochMilli(log.startTimeMs))}",
            confirmLabel = "Delete",
            onDismiss = { deleting = null },
            onConfirm = { viewModel.deleteLog(log) },
        )
    }
}

@Composable
private fun QsoItem(log: QsoLog, onClick: () -> Unit, onDelete: () -> Unit) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = if (log.isOpen) CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        log.callsign.ifEmpty { if (log.isOpen) "In progress" else "No callsign" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    if (!log.isOpen) Text("${log.rstSent}/${log.rstReceived}", style = MaterialTheme.typography.bodySmall, color = dim)
                }
                Text(
                    "${formatFrequency(log.frequencyHz)} · ${log.mode.replace('_', '-')}",
                    style = MaterialTheme.typography.bodySmall,
                    color = dim,
                )
                Text(UTC_TIME.format(Instant.ofEpochMilli(log.startTimeMs)), style = MaterialTheme.typography.bodySmall, color = dim)
                val details = listOf(log.operatorName, log.grid, log.comment).filter { it.isNotEmpty() }
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = dim)
                }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete QSO") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QsoSheet(log: QsoLog, onDismiss: () -> Unit, onSave: (QsoLog) -> Unit) {
    var callsign by rememberSaveable { mutableStateOf(log.callsign) }
    var rstSent by rememberSaveable { mutableStateOf(log.rstSent) }
    var rstReceived by rememberSaveable { mutableStateOf(log.rstReceived) }
    var name by rememberSaveable { mutableStateOf(log.operatorName) }
    var grid by rememberSaveable { mutableStateOf(log.grid) }
    var comment by rememberSaveable { mutableStateOf(log.comment) }
    val caps = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(if (log.isOpen) "Finish QSO" else "Edit QSO", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                callsign, { callsign = it.uppercase(Locale.ROOT) },
                label = { Text("Callsign") }, singleLine = true, keyboardOptions = caps, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(rstSent, { rstSent = it }, label = { Text("RST sent") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(rstReceived, { rstReceived = it }, label = { Text("RST received") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(name, { name = it }, label = { Text("Operator name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                grid, { grid = it.uppercase(Locale.ROOT) },
                label = { Text("Grid square") }, singleLine = true, keyboardOptions = caps, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(comment, { comment = it }, label = { Text("Comment") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(
                    enabled = callsign.isNotBlank(),
                    onClick = {
                        onSave(
                            log.copy(
                                callsign = callsign.trim(),
                                rstSent = rstSent.trim(),
                                rstReceived = rstReceived.trim(),
                                operatorName = name.trim(),
                                grid = grid.trim(),
                                comment = comment.trim(),
                            )
                        )
                    },
                ) { Text("Save") }
            }
        }
    }
}
