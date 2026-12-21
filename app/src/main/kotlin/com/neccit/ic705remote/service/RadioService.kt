package com.neccit.ic705remote.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.neccit.ic705remote.MainActivity
import com.neccit.ic705remote.R
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.audio.BluetoothAudioRouter
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.civ.CivFrame
import com.neccit.ic705remote.network.Ic705Session
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import com.neccit.ic705remote.network.model.SessionState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val CHANNEL_ID = "ic705_radio"
private const val NOTIFICATION_ID = 1
private const val TX_WATCHDOG_DEFAULT_S = 180
private const val METER_POLL_MS = 250L

@AndroidEntryPoint
class RadioService : LifecycleService() {
    @Inject lateinit var session: Ic705Session
    @Inject lateinit var civController: CivController
    @Inject lateinit var audioCapture: AudioCapture
    @Inject lateinit var audioPlayback: AudioPlayback
    @Inject lateinit var btRouter: BluetoothAudioRouter

    inner class RadioBinder : Binder() {
        val service: RadioService get() = this@RadioService
    }

    private val binder = RadioBinder()
    private var wakeLock: PowerManager.WakeLock? = null
    private var txWatchdogJob: Job? = null
    private var meterJob: Job? = null
    private var txStartMs = 0L
    var maxTxSeconds: Int = TX_WATCHDOG_DEFAULT_S
    private var sessionCivAddr: Int = 0xA4

    val sessionState: StateFlow<SessionState> get() = session.state

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        btRouter.register()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_CONNECT -> {
                val host = intent.getStringExtra(EXTRA_HOST) ?: return START_NOT_STICKY
                val user = intent.getStringExtra(EXTRA_USER) ?: ""
                val pass = intent.getStringExtra(EXTRA_PASS) ?: ""
                val profileId = intent.getLongExtra(EXTRA_PROFILE_ID, 0L)
                val civAddr = intent.getIntExtra(EXTRA_CIV_ADDR, 0xA4)
                sessionCivAddr = civAddr
                startForeground(NOTIFICATION_ID, buildNotification("Connecting to $host"),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
                acquireWakeLock()
                lifecycleScope.launch {
                    val result = session.connect(host, user, pass, civAddr)
                    if (result.isSuccess) {
                        onConnected(profileId)
                    } else {
                        updateNotification("Connection failed")
                        releaseWakeLock()
                    }
                }
            }
            ACTION_DISCONNECT -> lifecycleScope.launch { doDisconnect() }
            ACTION_PTT_ON -> lifecycleScope.launch { onPttDown() }
            ACTION_PTT_OFF -> lifecycleScope.launch { onPttUp() }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return binder
    }

    private fun onConnected(profileId: Long) {
        updateNotification("Connected")
        // civCommands() returns SharedFlow<ByteArray>; CivController wraps in CivFrame internally
        civController.attach(
            civBytes = session.civCommands(),
            sender = { frame -> session.sendCiv(frame.bytes) },
            scope = lifecycleScope,
            civAddress = sessionCivAddr,
        )
        startAudio()
        startMeterPolling()
        lifecycleScope.launch { civController.pollAll() }
    }

    private fun startAudio() {
        val rxShared = session.rxAudio()
            .shareIn(lifecycleScope, SharingStarted.Lazily, replay = 0)
        audioPlayback.start(lifecycleScope, rxShared, sampleRate = 16000)
        lifecycleScope.launch(Dispatchers.IO) {
            audioCapture.frames.collect { samples ->
                session.sendTxAudio(samples)
            }
        }
    }

    private fun startMeterPolling() {
        meterJob = lifecycleScope.launch {
            var tick = 0
            while (isActive) {
                civController.pollMeters()
                if (tick % 4 == 0) civController.pollFrequency()  // every ~1s
                tick++
                delay(METER_POLL_MS)
            }
        }
    }

    suspend fun onPttDown() {
        if (txStartMs > 0) return
        txStartMs = System.currentTimeMillis()
        session.setPtt(true)
        audioCapture.start(lifecycleScope, sampleRate = 16000)
        startTxWatchdog()
        updateNotification("TRANSMITTING")
    }

    suspend fun onPttUp() {
        if (txStartMs == 0L) return
        txStartMs = 0L
        txWatchdogJob?.cancel()
        session.setPtt(false)
        audioCapture.stop()
        updateNotification("Connected")
    }

    private fun startTxWatchdog() {
        txWatchdogJob?.cancel()
        txWatchdogJob = lifecycleScope.launch {
            delay(maxTxSeconds * 1000L)
            if (txStartMs > 0) {
                onPttUp()
            }
        }
    }

    private suspend fun doDisconnect() {
        if (txStartMs > 0) onPttUp()
        meterJob?.cancel()
        audioPlayback.stop()
        audioCapture.stop()
        session.disconnect()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        btRouter.unregister()
        releaseWakeLock()
        lifecycleScope.launch {
            audioPlayback.stop()
            audioCapture.stop()
            session.disconnect()
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IC705Remote:RadioSession")
            .also { it.acquire(4 * 60 * 60 * 1000L) } // max 4h
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        val ch = NotificationChannel(CHANNEL_ID, "Radio Session", NotificationManager.IMPORTANCE_LOW)
        ch.description = "IC-705 remote control session"
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val intent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("IC-705 Remote")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_radio_notification)
            .setContentIntent(intent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_CONNECT = "com.neccit.ic705remote.CONNECT"
        const val ACTION_DISCONNECT = "com.neccit.ic705remote.DISCONNECT"
        const val ACTION_PTT_ON = "com.neccit.ic705remote.PTT_ON"
        const val ACTION_PTT_OFF = "com.neccit.ic705remote.PTT_OFF"
        const val EXTRA_HOST = "host"
        const val EXTRA_USER = "user"
        const val EXTRA_PASS = "pass"
        const val EXTRA_PROFILE_ID = "profile_id"
        const val EXTRA_CIV_ADDR = "civ_addr"
    }
}
