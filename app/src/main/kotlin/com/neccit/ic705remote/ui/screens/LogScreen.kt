package com.neccit.ic705remote.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.data.db.entity.QsoLog
import com.neccit.ic705remote.viewmodel.LogViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    onBack: () -> Unit,
    currentFreqHz: Long = 14_100_000L,
    currentMode: String = "USB",
    profileId: Long = 0L,
    viewModel: LogViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val activeQsoId by viewModel.activeQsoId.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showNewQsoSheet by remember { mutableStateOf(false) }
    var finishingQsoId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(errorMessage) {
        if (errorMessage.isNotEmpty()) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.clearError()
        }
    }

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("QSO Log")
                        if (activeQsoId != null) {
                            Spacer(Modifier.width(8.dp))
                            Badge(
                                containerColor = Color(0xFFF44336),
                                modifier = Modifier.semantics { contentDescription = "Active QSO in progress" }
                            ) {
                                Icon(
                                    Icons.Default.RadioButtonChecked,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Navigate back" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.exportAdif { adif ->
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, adif)
                                    putExtra(Intent.EXTRA_SUBJECT, "IC-705 ADIF Log")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export ADIF"))
                            }
                        },
                        modifier = Modifier.semantics { contentDescription = "Export ADIF log file" }
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (activeQsoId != null) {
                        finishingQsoId = activeQsoId
                    } else {
                        viewModel.startQso(currentFreqHz, currentMode, profileId)
                        showNewQsoSheet = true
                    }
                },
                modifier = Modifier.semantics {
                    contentDescription = if (activeQsoId != null)
                        "Finish active QSO"
                    else
                        "Start new QSO"
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No QSOs logged yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tap + to log a new QSO",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item { Spacer(Modifier.height(8.dp)) }
                items(logs.sortedByDescending { it.startTimeMs }, key = { it.id }) { log ->
                    QsoLogItem(
                        log = log,
                        isActive = log.id == activeQsoId,
                        onFinish = { finishingQsoId = log.id },
                        onDelete = { viewModel.deleteLog(log) }
                    )
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }

    // Finish QSO bottom sheet
    finishingQsoId?.let { qsoId ->
        FinishQsoSheet(
            qsoId = qsoId,
            onDismiss = { finishingQsoId = null },
            onFinish = { callsign, rstSent, rstRcvd, name, grid, comment ->
                viewModel.finishQso(qsoId, callsign, rstSent, rstRcvd, name, grid, comment)
                finishingQsoId = null
            }
        )
    }
}

@Composable
private fun QsoLogItem(
    log: QsoLog,
    isActive: Boolean,
    onFinish: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    val containerColor = if (isActive) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.surfaceVariant

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "QSO with ${log.callsign.ifEmpty { "unknown" }}, " +
                    "${log.frequencyHz / 1_000.0} kHz, ${log.mode}, " +
                    "RST sent ${log.rstSent} received ${log.rstReceived}"
            },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isActive) {
                        Icon(
                            Icons.Default.RadioButtonChecked,
                            contentDescription = "Active",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = log.callsign.ifEmpty { "(no callsign)" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${log.rstSent}/${log.rstReceived}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${log.frequencyHz / 1_000.0} kHz · ${log.mode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateFmt.format(Date(log.startTimeMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (log.operatorName.isNotEmpty() || log.grid.isNotEmpty()) {
                    Text(
                        text = listOf(log.operatorName, log.grid).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isActive) {
                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.semantics { contentDescription = "Finish QSO with ${log.callsign}" }
                    ) { Text("Finish") }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.semantics { contentDescription = "Delete QSO with ${log.callsign.ifEmpty { "unknown" }}" }
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinishQsoSheet(
    qsoId: Long,
    onDismiss: () -> Unit,
    onFinish: (callsign: String, rstSent: String, rstRcvd: String, name: String, grid: String, comment: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var callsign by remember { mutableStateOf("") }
    var rstSent by remember { mutableStateOf("59") }
    var rstRcvd by remember { mutableStateOf("59") }
    var name by remember { mutableStateOf("") }
    var grid by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Log QSO", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = callsign,
                onValueChange = { callsign = it.uppercase() },
                label = { Text("Callsign") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Callsign input" }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rstSent,
                    onValueChange = { rstSent = it },
                    label = { Text("RST Sent") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "RST sent input" }
                )
                OutlinedTextField(
                    value = rstRcvd,
                    onValueChange = { rstRcvd = it },
                    label = { Text("RST Rcvd") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "RST received input" }
                )
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Operator Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Operator name input" }
            )
            OutlinedTextField(
                value = grid,
                onValueChange = { grid = it.uppercase() },
                label = { Text("Grid Square") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Grid square input" }
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "QSO comment input" }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics { contentDescription = "Cancel logging QSO" }
                ) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onFinish(callsign, rstSent, rstRcvd, name, grid, comment) },
                    modifier = Modifier.semantics { contentDescription = "Save QSO log entry" }
                ) { Text("Log QSO") }
            }
        }
    }
}
