package com.neccit.ic705remote.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Routes call audio (mic and speaker) through a connected Bluetooth headset. */
@Singleton
class BluetoothAudioRouter @Inject constructor(@ApplicationContext context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var active = false

    /** Returns false if no headset is connected. */
    fun enable(): Boolean {
        if (active) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val headset = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            } ?: return false
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            active = audioManager.setCommunicationDevice(headset)
            if (!active) audioManager.mode = AudioManager.MODE_NORMAL
        } else {
            val connected = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            if (!connected) return false
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.startBluetoothSco()
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = true
            active = true
        }
        return active
    }

    fun disable() {
        if (!active) return
        active = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = false
            @Suppress("DEPRECATION")
            audioManager.stopBluetoothSco()
        }
        audioManager.mode = AudioManager.MODE_NORMAL
    }
}
