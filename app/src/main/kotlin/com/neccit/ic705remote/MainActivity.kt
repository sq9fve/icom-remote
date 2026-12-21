package com.neccit.ic705remote

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.neccit.ic705remote.navigation.Ic705NavGraph
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.service.RadioService
import com.neccit.ic705remote.settings.PttMode
import com.neccit.ic705remote.ui.theme.Ic705RemoteTheme
import com.neccit.ic705remote.ui.theme.isDark
import com.neccit.ic705remote.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: Ic705Session
    private val settingsViewModel: SettingsViewModel by viewModels()
    private var volumeKeyHeld = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val sessionState by session.state.collectAsStateWithLifecycle()
            val dark = settings.theme.isDark()

            // System bar icons must follow the app's theme, not the phone's.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val view = LocalView.current
            val keepOn = settings.keepScreenOn && sessionState is SessionState.Streaming
            DisposableEffect(keepOn) {
                view.keepScreenOn = keepOn
                onDispose { view.keepScreenOn = false }
            }

            Ic705RemoteTheme(dark = dark, dynamicColor = settings.dynamicColor) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Ic705NavGraph(navController = rememberNavController())
                }
            }
        }
    }

    /** Volume keys act as PTT when that mode is selected and a radio is connected. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val enabled = settingsViewModel.settings.value.pttMode == PttMode.HARDWARE &&
            session.state.value is SessionState.Streaming
        if (!isVolumeKey(keyCode) || !enabled) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0 && !volumeKeyHeld) {
            volumeKeyHeld = true
            RadioService.setPtt(this, true)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (!isVolumeKey(keyCode) || !volumeKeyHeld) return super.onKeyUp(keyCode, event)
        releaseVolumePtt()
        return true
    }

    private fun isVolumeKey(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP

    override fun onPause() {
        releaseVolumePtt() // the key-up event would go to another window
        super.onPause()
    }

    private fun releaseVolumePtt() {
        if (!volumeKeyHeld) return
        volumeKeyHeld = false
        if (session.state.value is SessionState.Streaming) RadioService.setPtt(this, false)
    }
}
