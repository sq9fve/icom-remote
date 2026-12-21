package com.neccit.ic705remote.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.viewmodel.MemoryViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MemoryScreen(
    onBack: () -> Unit,
    profileId: Long = 0L,
    viewModel: MemoryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingChannel by remember { mutableStateOf<MemoryChannel?>(null) }
    var longPressedChannel by remember { mutableStateOf<MemoryChannel?>(null) }
    var showContextMenu by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadForProfile(profileId)
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage.isNotEmpty()) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.clearError()
        }
    }

    BackHandler { onBack() }

    val filtered = channels.filter { ch ->
        searchQuery.isBlank() ||
            ch.name.contains(searchQuery, ignoreCase = true) ||
            ch.channelNumber.toString().contains(searchQuery) ||
            ch.mode.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Memory Channels") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Navigate back" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    // Sync from radio
                    IconButton(
                        onClick = { if (!isSyncing) viewModel.syncFromRadio(profileId) },
                        modifier = Modifier.semantics { contentDescription = "Sync memory channels from radio" }
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null)
                        }
                    }
                    // Export / Import menu
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.semantics { contentDescription = "Export or import channels" }
                    ) {
                        Icon(Icons.Default.ImportExport, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Export JSON") },
                            onClick = {
                                menuExpanded = false
                                val json = viewModel.exportJson()
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_TEXT, json)
                                    putExtra(Intent.EXTRA_SUBJECT, "IC-705 Memory Channels")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export channels"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import JSON") },
                            onClick = {
                                menuExpanded = false
                                showImportDialog = true
                            }
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.semantics { contentDescription = "Add memory channel" }
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search channels") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = "Search memory channels" }
            )

            // Sync progress
            if (isSyncing) {
                Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(
                        "Syncing channel $syncProgress / 100...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { syncProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            if (channels.isEmpty()) "No channels stored. Tap Sync to read from radio."
                            else "No channels match your search.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { ch ->
                        MemoryChannelItem(
                            channel = ch,
                            onTap = { viewModel.tuneToChannel(ch) },
                            onLongPress = {
                                longPressedChannel = ch
                                showContextMenu = true
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }

    // Context menu for long-pressed channel
    longPressedChannel?.let { ch ->
        if (showContextMenu) {
            AlertDialog(
                onDismissRequest = { showContextMenu = false; longPressedChannel = null },
                title = { Text("CH ${ch.channelNumber}: ${ch.name}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${ch.frequencyHz / 1_000.0} kHz · ${ch.mode}", style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(
                            onClick = {
                                editingChannel = ch
                                showContextMenu = false
                            },
                            modifier = Modifier.semantics { contentDescription = "Edit channel ${ch.channelNumber}" }
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                viewModel.deleteChannel(ch)
                                showContextMenu = false
                                longPressedChannel = null
                            },
                            modifier = Modifier.semantics { contentDescription = "Delete channel ${ch.channelNumber}" }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showContextMenu = false; longPressedChannel = null },
                        modifier = Modifier.semantics { contentDescription = "Dismiss menu" }
                    ) { Text("Cancel") }
                }
            )
        }
    }

    // Add channel dialog
    if (showAddDialog) {
        ChannelEditDialog(
            channel = null,
            profileId = profileId,
            onDismiss = { showAddDialog = false },
            onSave = { ch ->
                viewModel.saveChannel(ch)
                showAddDialog = false
            }
        )
    }

    // Edit channel dialog
    editingChannel?.let { ch ->
        ChannelEditDialog(
            channel = ch,
            profileId = profileId,
            onDismiss = { editingChannel = null },
            onSave = { updated ->
                viewModel.saveChannel(updated)
                editingChannel = null
            }
        )
    }

    // Import JSON dialog
    if (showImportDialog) {
        var importText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import JSON") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("Paste JSON here") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "JSON import text area" }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importJson(importText, profileId)
                        showImportDialog = false
                    },
                    modifier = Modifier.semantics { contentDescription = "Confirm import" }
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showImportDialog = false },
                    modifier = Modifier.semantics { contentDescription = "Cancel import" }
                ) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryChannelItem(
    channel: MemoryChannel,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .semantics {
                contentDescription = "Channel ${channel.channelNumber}: ${channel.name}, " +
                    "${channel.frequencyHz / 1_000.0} kHz, ${channel.mode}. Tap to tune, long-press for options."
            },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Channel number badge
            Text(
                text = "%03d".format(channel.channelNumber),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(40.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name.ifEmpty { "---" },
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "${channel.frequencyHz / 1_000.0} kHz · ${channel.mode} · FIL${channel.filter}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChannelEditDialog(
    channel: MemoryChannel?,
    profileId: Long,
    onDismiss: () -> Unit,
    onSave: (MemoryChannel) -> Unit,
) {
    var chNum by remember { mutableStateOf(channel?.channelNumber?.toString() ?: "") }
    var chName by remember { mutableStateOf(channel?.name ?: "") }
    var freqKhz by remember { mutableStateOf(channel?.let { it.frequencyHz / 1000 }?.toString() ?: "") }
    var mode by remember { mutableStateOf(channel?.mode ?: "USB") }
    var filter by remember { mutableStateOf(channel?.filter ?: 1) }
    var hasError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (channel == null) "Add Channel" else "Edit Channel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = chNum,
                    onValueChange = { chNum = it },
                    label = { Text("Channel Number (0-99)") },
                    singleLine = true,
                    isError = hasError && chNum.toIntOrNull()?.let { it !in 0..99 } != false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Channel number input" }
                )
                OutlinedTextField(
                    value = chName,
                    onValueChange = { chName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Channel name input" }
                )
                OutlinedTextField(
                    value = freqKhz,
                    onValueChange = { freqKhz = it },
                    label = { Text("Frequency (kHz)") },
                    singleLine = true,
                    isError = hasError && freqKhz.toLongOrNull() == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Frequency in kilohertz input" }
                )
                OutlinedTextField(
                    value = mode,
                    onValueChange = { mode = it.uppercase() },
                    label = { Text("Mode (USB/LSB/CW/FM...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Radio mode input" }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Filter: ", style = MaterialTheme.typography.bodyMedium)
                    listOf(1, 2, 3).forEach { f ->
                        androidx.compose.material3.FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text("$f") },
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .semantics { contentDescription = "Filter $f" }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val num = chNum.toIntOrNull()
                    val hz = freqKhz.toLongOrNull()?.times(1000L)
                    if (num == null || num !in 0..99 || hz == null || mode.isBlank()) {
                        hasError = true
                        return@Button
                    }
                    val updated = MemoryChannel(
                        id = channel?.id ?: 0L,
                        profileId = profileId,
                        channelNumber = num,
                        name = chName.trim(),
                        frequencyHz = hz,
                        mode = mode.trim().uppercase(),
                        filter = filter,
                    )
                    onSave(updated)
                },
                modifier = Modifier.semantics { contentDescription = "Save channel" }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.semantics { contentDescription = "Cancel editing channel" }
            ) { Text("Cancel") }
        }
    )
}
