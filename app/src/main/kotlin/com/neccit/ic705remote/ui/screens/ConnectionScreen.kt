package com.neccit.ic705remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.model.RadioModel
import com.neccit.ic705remote.network.MAX_ATTEMPTS
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.ui.components.ConfirmDialog
import com.neccit.ic705remote.ui.components.EmptyState
import com.neccit.ic705remote.ui.components.SnackbarMessage
import com.neccit.ic705remote.ui.theme.StatusColors
import com.neccit.ic705remote.viewmodel.ConnectionViewModel
import java.text.DateFormat
import java.util.Date

private fun newProfile(host: String = "") = Profile(name = "", host = host, username = "", encryptedPassword = "")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionScreen(
    onOpenControls: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    viewModel: ConnectionViewModel = hiltViewModel(),
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val discoveredHosts by viewModel.discoveredHosts.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarMessage(errorMessage, snackbar, viewModel::clearError)

    var editing by remember { mutableStateOf<Profile?>(null) }
    var deleting by remember { mutableStateOf<Profile?>(null) }
    var showDiscovery by rememberSaveable { mutableStateOf(false) }

    // Open the controls only when a connection completes, so Back from there works while connected.
    var connecting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sessionState) {
        if (sessionState is SessionState.Streaming && connecting) {
            connecting = false
            onOpenControls()
        } else if (sessionState.isConnecting) {
            connecting = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ICOM Remote") },
                actions = {
                    IconButton(onClick = { viewModel.discoverRadios(); showDiscovery = true }) {
                        Icon(Icons.Default.Search, "Find radios on this network")
                    }
                    IconButton(onClick = onOpenLog) { Icon(Icons.AutoMirrored.Filled.MenuBook, "QSO log") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings") }
                    TextButton(onClick = onExit) { Text("EXIT") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = newProfile() },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add radio") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        val list = profiles ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            (sessionState as? SessionState.Error)?.let { ErrorBanner(it.message) }
            if (list.isEmpty()) {
                EmptyState("No radios yet", "Add your radio, or tap the search icon to find it on this network.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list, key = { it.id }) { profile ->
                        ProfileCard(
                            profile = profile,
                            sessionState = sessionState,
                            onConnect = { viewModel.connect(profile) },
                            onDisconnect = viewModel::disconnect,
                            onOpen = onOpenControls,
                            onEdit = { editing = profile },
                            onDelete = { deleting = profile },
                        )
                    }
                }
            }
        }
    }

    editing?.let { profile ->
        ProfileDialog(
            initial = profile,
            onDismiss = { editing = null },
            onSave = { updated, password -> viewModel.saveProfile(updated, password); editing = null },
        )
    }
    deleting?.let { profile ->
        ConfirmDialog(
            title = "Delete ${profile.name}?",
            text = "The saved address and password will be removed.",
            confirmLabel = "Delete",
            onDismiss = { deleting = null },
            onConfirm = { viewModel.deleteProfile(profile) },
        )
    }
    if (showDiscovery) {
        DiscoverySheet(
            hosts = discoveredHosts,
            isDiscovering = isDiscovering,
            onDismiss = { showDiscovery = false },
            onRetry = viewModel::discoverRadios,
            onSelect = { host -> showDiscovery = false; editing = newProfile(host) },
        )
    }
}

private val SessionState.isConnecting: Boolean
    get() = this is SessionState.Probing || this is SessionState.LoggingIn || this is SessionState.TokenIssued

private val SessionState.attempt: Int
    get() = when (this) {
        is SessionState.Probing -> attempt
        is SessionState.LoggingIn -> attempt
        else -> 1
    }

private val SessionState.host: String?
    get() = when (this) {
        is SessionState.Probing -> host
        is SessionState.LoggingIn -> host
        is SessionState.TokenIssued -> host
        is SessionState.Streaming -> host
        else -> null
    }

@Composable
private fun ErrorBanner(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Text(message, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProfileCard(
    profile: Profile,
    sessionState: SessionState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isMine = sessionState.host == profile.host
    val isConnected = isMine && sessionState is SessionState.Streaming
    val isConnecting = isMine && sessionState.isConnecting
    val idle = sessionState is SessionState.Idle || sessionState is SessionState.Error

    val status = when {
        isConnected -> "Connected"
        isConnecting && sessionState.attempt > 1 ->
            "No answer, attempt ${sessionState.attempt} of $MAX_ATTEMPTS. The radio may still be closing its last session."
        isConnecting -> "Connecting…"
        profile.lastConnectedAt > 0 -> "Last connected " +
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(profile.lastConnectedAt))
        else -> "Never connected"
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${profile.model} · ${profile.host}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Changing the profile in use would have no effect until the next connection.
                IconButton(onClick = onEdit, enabled = !isMine) { Icon(Icons.Default.Edit, "Edit ${profile.name}") }
                IconButton(onClick = onDelete, enabled = !isMine) { Icon(Icons.Default.Delete, "Delete ${profile.name}") }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dot = when {
                    isConnected -> StatusColors.Good
                    isConnecting -> StatusColors.Warning
                    else -> MaterialTheme.colorScheme.outline
                }
                Box(Modifier.size(10.dp).background(dot, CircleShape))
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                when {
                    isConnected -> {
                        OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                        Button(onClick = onOpen) { Text("Open") }
                    }
                    isConnecting -> {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        OutlinedButton(onClick = onDisconnect) { Text("Cancel") }
                    }
                    else -> Button(onClick = onConnect, enabled = idle) { Text("Connect") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileDialog(initial: Profile, onDismiss: () -> Unit, onSave: (Profile, password: String?) -> Unit) {
    val isNew = initial.id == 0L
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var host by rememberSaveable { mutableStateOf(initial.host) }
    var user by rememberSaveable { mutableStateOf(initial.username) }
    var pass by remember { mutableStateOf("") } // not saveable: never written to the state bundle
    var model by rememberSaveable {
        mutableStateOf(RadioModel.entries.firstOrNull { it.displayName == initial.model } ?: RadioModel.IC_705)
    }
    var modelMenuOpen by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && host.isNotBlank() && user.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add radio" else "Edit radio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    host, { host = it },
                    label = { Text("IP address or host") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    user, { user = it.take(16) },
                    label = { Text("Network user") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    pass, { pass = it.take(16) },
                    label = { Text("Password") },
                    supportingText = if (isNew) null else ({ Text("Leave empty to keep the current one") }),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(expanded = modelMenuOpen, onExpandedChange = { modelMenuOpen = it }) {
                    OutlinedTextField(
                        value = model.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Model") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(modelMenuOpen) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                    )
                    ExposedDropdownMenu(expanded = modelMenuOpen, onDismissRequest = { modelMenuOpen = false }) {
                        RadioModel.entries.forEach {
                            DropdownMenuItem(
                                text = { Text(it.displayName) },
                                onClick = { model = it; modelMenuOpen = false },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    val updated = initial.copy(
                        name = name.trim(),
                        host = host.trim(),
                        username = user.trim(),
                        model = model.displayName,
                        civAddress = if (model.displayName == initial.model) initial.civAddress else model.defaultCivAddress,
                    )
                    onSave(updated, pass.ifEmpty { null })
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverySheet(
    hosts: List<String>,
    isDiscovering: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Radios on this network", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (isDiscovering) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else TextButton(onClick = onRetry) { Text("Search again") }
            }
            hosts.forEach { host ->
                Card(onClick = { onSelect(host) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp)) {
                        Text(host, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.weight(1f).width(8.dp))
                        Text("Add", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (hosts.isEmpty() && !isDiscovering) {
                Text(
                    "Nothing found. Check that the radio is on, connected to the same Wi-Fi, and has Network Control turned on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
