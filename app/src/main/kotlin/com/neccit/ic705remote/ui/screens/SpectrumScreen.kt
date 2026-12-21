package com.neccit.ic705remote.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.components.ScopePanel
import com.neccit.ic705remote.ui.components.TuningKnob
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.ui.components.rememberScopeState
import com.neccit.ic705remote.viewmodel.MainControlViewModel

/** Full-screen spectrum. The dial sits beside the waterfall, never over a signal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpectrumScreen(onBack: () -> Unit, viewModel: MainControlViewModel = hiltViewModel()) {
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val connected = sessionState is SessionState.Streaming
    val scope = rememberScopeState(viewModel, active = connected)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(formatFrequency(radioState.frequencyHz), fontFamily = FontFamily.Monospace) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            if (maxWidth > maxHeight) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScopePanel(scope, connected, radioState.frequencyHz, viewModel, Modifier.weight(1f))
                    TuningKnob(viewModel::tuneBy, 220.dp, Modifier.padding(12.dp))
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ScopePanel(scope, connected, radioState.frequencyHz, viewModel, Modifier.weight(1f))
                    TuningKnob(viewModel::tuneBy, 200.dp, Modifier.padding(12.dp))
                }
            }
        }
    }
}
