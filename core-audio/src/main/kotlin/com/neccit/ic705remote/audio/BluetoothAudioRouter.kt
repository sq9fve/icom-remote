package com.neccit.ic705remote.audio

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BluetoothAudioRouter @Inject constructor(
    private val context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val btAdapter = BluetoothAdapter.getDefaultAdapter()

    private val _scoState = MutableStateFlow(ScoState.DISCONNECTED)
    val scoState: StateFlow<ScoState> = _scoState.asStateFlow()

    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)) {
                AudioManager.SCO_AUDIO_STATE_CONNECTED -> _scoState.value = ScoState.CONNECTED
                AudioManager.SCO_AUDIO_STATE_DISCONNECTED -> _scoState.value = ScoState.DISCONNECTED
                AudioManager.SCO_AUDIO_STATE_CONNECTING -> _scoState.value = ScoState.CONNECTING
            }
        }
    }

    fun register() {
        context.registerReceiver(scoReceiver, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
    }

    fun unregister() {
        try { context.unregisterReceiver(scoReceiver) } catch (_: Exception) {}
    }

    fun startSco() {
        _scoState.value = ScoState.CONNECTING
        audioManager.startBluetoothSco()
        audioManager.isBluetoothScoOn = true
    }

    fun stopSco() {
        audioManager.stopBluetoothSco()
        audioManager.isBluetoothScoOn = false
        _scoState.value = ScoState.DISCONNECTED
    }

    val isHeadsetConnected: Boolean
        get() = btAdapter?.getProfileConnectionState(BluetoothProfile.HEADSET) ==
                BluetoothProfile.STATE_CONNECTED

    enum class ScoState { DISCONNECTED, CONNECTING, CONNECTED }
}
