package com.neccit.ic705remote.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.ui.components.BackButton
import com.neccit.ic705remote.ui.components.ScopePanel
import com.neccit.ic705remote.ui.components.TuningRuler
import com.neccit.ic705remote.ui.components.formatFrequency
import com.neccit.ic705remote.ui.components.rememberScopeState
import com.neccit.ic705remote.ui.theme.FrequencyFont
import com.neccit.ic705remote.viewmodel.MainControlViewModel

/** Full-screen spectrum. The ruler sits beside the waterfall, never over a signal. */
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
                title = { Text(formatFrequency(radioState.frequencyHz), fontFamily = FrequencyFont) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { innerPadding ->
        Row(Modifier.fillMaxSize().padding(innerPadding)) {
            ScopePanel(scope, connected, radioState.frequencyHz, viewModel, Modifier.weight(1f))
            TuningRuler(viewModel::tuneBy, Modifier.fillMaxHeight().padding(8.dp))
        }
    }
}
