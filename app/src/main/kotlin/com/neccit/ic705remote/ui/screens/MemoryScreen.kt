package com.neccit.ic705remote.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.components.ConfirmDialog
import com.neccit.ic705remote.ui.components.EmptyState
import com.neccit.ic705remote.ui.components.SnackbarMessage
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.ui.components.formatKhz
import com.neccit.ic705remote.ui.components.parseKhz
import com.neccit.ic705remote.viewmodel.MAX_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MEMORY_CHANNELS
import com.neccit.ic705remote.viewmodel.MIN_FREQUENCY_HZ
import com.neccit.ic705remote.viewmodel.MemoryViewModel

private enum class MemoryDialog { SYNC, IMPORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(onBack: () -> Unit, viewModel: MemoryViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessage(message, snackbar, viewModel::clearMessage)

    var query by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf<MemoryDialog?>(null) }
    var editing by remember { mutableStateOf<MemoryChannel?>(null) }
    var deleting by remember { mutableStateOf<MemoryChannel?>(null) }

    val all = channels
    val filtered = remember(all, query) {
        val q = query.trim()
        all.orEmpty().filter {
            q.isEmpty() || it.name.contains(q, true) || it.channelNumber.toString() == q ||
                it.mode.contains(q, true) || formatKhz(it.frequencyHz).startsWith(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Memory channels") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { dialog = MemoryDialog.SYNC }, enabled = syncProgress == null) {
                        Icon(Icons.Default.Sync, "Read from radio")
                    }
                    ImportExportMenu(
                        onExport = {
                            viewModel.exportJson { json ->
                                val share = Intent(Intent.ACTION_SEND)
                                    .setType("application/json")
                                    .putExtra(Intent.EXTRA_TEXT, json)
                                context.startActivity(Intent.createChooser(share, "Export channels"))
                            }
                        },
                        onImport = { dialog = MemoryDialog.IMPORT },
                    )
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                val used = all.orEmpty().map { it.channelNumber }.toSet()
                val free = (0 until MEMORY_CHANNELS).firstOrNull { it !in used } ?: 0
                editing = MemoryChannel(profileId = 0, channelNumber = free, frequencyHz = 0, mode = RadioMode.USB.name)
            }) { Icon(Icons.Default.Add, "Add channel") }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            syncProgress?.let { done ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Reading channel $done of $MEMORY_CHANNELS", style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { done / MEMORY_CHANNELS.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
            when {
                all == null -> Unit
                all.isEmpty() -> EmptyState("No channels yet", "Read them from the radio, import a list, or add one by hand.")
                else -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                    if (filtered.isEmpty()) {
                        EmptyState("No matches", "Search by name, number, mode or frequency.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filtered, key = { it.id }) { ch ->
                                ChannelItem(
                                    channel = ch,
                                    onTune = { viewModel.tuneToChannel(ch) },
                                    onEdit = { editing = ch },
                                    onDelete = { deleting = ch },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { ch ->
        ChannelDialog(ch, onDismiss = { editing = null }, onSave = { viewModel.saveChannel(it); editing = null })
    }
    deleting?.let { ch ->
        ConfirmDialog(
            title = "Delete channel ${ch.channelNumber}?",
            text = "It is removed from this app only, not from the radio.",
            confirmLabel = "Delete",
            onDismiss = { deleting = null },
            onConfirm = { viewModel.deleteChannel(ch) },
        )
    }
    when (dialog) {
        MemoryDialog.SYNC -> ConfirmDialog(
            title = "Read channels from the radio?",
            text = "The radio steps through its memories for up to a minute. The list in this app is then replaced; names are kept.",
            confirmLabel = "Read",
            onDismiss = { dialog = null },
            onConfirm = viewModel::syncFromRadio,
        )
        MemoryDialog.IMPORT -> ImportDialog(onDismiss = { dialog = null }, onImport = viewModel::importJson)
        null -> Unit
    }
}

@Composable
private fun ImportExportMenu(onExport: () -> Unit, onImport: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Default.ImportExport, "Import or export") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Export JSON") }, onClick = { expanded = false; onExport() })
            DropdownMenuItem(text = { Text("Import JSON") }, onClick = { expanded = false; onImport() })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelItem(channel: MemoryChannel, onTune: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClickLabel = "Tune", onLongClickLabel = "Options", onLongClick = { menuOpen = true }, onClick = onTune)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                channel.channelNumber.toString().padStart(2, '0'),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(40.dp),
            )
            Column(Modifier.weight(1f)) {
                if (channel.name.isNotEmpty()) Text(channel.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${formatFrequency(channel.frequencyHz)} · ${channel.mode.replace('_', '-')} · FIL${channel.filter}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Channel options") }
                DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import JSON") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Paste an exported list") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onImport(text); onDismiss() }, enabled = text.isNotBlank()) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelDialog(channel: MemoryChannel, onDismiss: () -> Unit, onSave: (MemoryChannel) -> Unit) {
    var number by rememberSaveable { mutableStateOf(channel.channelNumber.toString()) }
    var name by rememberSaveable { mutableStateOf(channel.name) }
    var khz by rememberSaveable { mutableStateOf(if (channel.frequencyHz > 0) formatKhz(channel.frequencyHz) else "") }
    var mode by rememberSaveable { mutableStateOf(channel.mode) }
    var filter by rememberSaveable { mutableIntStateOf(channel.filter) }

    val parsedNumber = number.toIntOrNull()?.takeIf { it in 0 until MEMORY_CHANNELS }
    val parsedHz = parseKhz(khz, MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (channel.id == 0L) "Add channel" else "Edit channel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    number, { number = it },
                    label = { Text("Channel (0-99)") },
                    isError = parsedNumber == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    khz, { khz = it },
                    label = { Text("Frequency (kHz)") },
                    isError = khz.isNotEmpty() && parsedHz == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RadioMode.entries.forEach { m ->
                        FilterChip(selected = mode == m.name, onClick = { mode = m.name }, label = { Text(m.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..3).forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("FIL$f") }) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedNumber != null && parsedHz != null,
                onClick = {
                    onSave(
                        channel.copy(
                            channelNumber = parsedNumber!!,
                            name = name.trim(),
                            frequencyHz = parsedHz!!,
                            mode = mode,
                            filter = filter,
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
