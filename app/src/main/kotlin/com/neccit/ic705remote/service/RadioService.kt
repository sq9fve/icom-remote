package com.neccit.ic705remote.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.neccit.ic705remote.MainActivity
import com.neccit.ic705remote.R
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.audio.BluetoothAudioRouter
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.repository.ProfileRepository
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.recording.QsoRecorder
import com.neccit.ic705remote.settings.AppSettings
import com.neccit.ic705remote.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val CHANNEL_ID = "ic705_radio"
private const val NOTIFICATION_ID = 1
private const val METER_POLL_MS = 200L
private const val STATUS_POLL_EVERY = 5 // meter polls
private const val UNKEY_REPEATS = 3
private const val UNKEY_REPEAT_GAP_MS = 40L

/** Owns the radio session: connection, audio, polling and the transmitter. */
@AndroidEntryPoint
class RadioService : LifecycleService() {
    @Inject lateinit var session: Ic705Session
    @Inject lateinit var civController: CivController
    @Inject lateinit var audioCapture: AudioCapture
    @Inject lateinit var audioPlayback: AudioPlayback
    @Inject lateinit var btRouter: BluetoothAudioRouter
    @Inject lateinit var recorder: QsoRecorder
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    private var sessionJob: Job? = null
    private var sessionSampleRate = 16000
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    // Everything below is guarded by pttLock, so a quick press and release can't interleave.
    private val pttLock = Mutex()
    private var transmitting = false
    private var txWatchdogJob: Job? = null

    private val focusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioPlayback.playbackAttributes)
            .setOnAudioFocusChangeListener(::onAudioFocusChange)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Radio session", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_CONNECT -> connect(intent.getLongExtra(EXTRA_PROFILE_ID, 0L))
            ACTION_DISCONNECT -> disconnect()
            ACTION_PTT_ON -> lifecycleScope.launch { key() }
            ACTION_PTT_OFF -> lifecycleScope.launch { unkey() }
            ACTION_RECORD_ON -> lifecycleScope.launch {
                if (session.state.value is SessionState.Streaming) {
                    recorder.start(civController.radioState.value, sessionSampleRate)
                }
            }
            ACTION_RECORD_OFF -> lifecycleScope.launch { recorder.stop() }
        }
        return START_NOT_STICKY // a restarted service would have no session to resume
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        disconnect() // closing the app ends the session; it also unkeys first
    }

    // ── Session ─────────────────────────────────────────────────────────────
    private fun connect(profileId: Long) {
        val previous = sessionJob
        if (previous?.isActive == true && session.state.value.isLive) return
        enterForeground("Connecting…")
        sessionJob = lifecycleScope.launch {
            val self = coroutineContext[Job]
            previous?.cancelAndJoin()
            try {
                val profile = profileRepository.getById(profileId) ?: return@launch
                enterForeground("Connecting to ${profile.name}")
                runSession(profile, settingsRepository.settings.first())
            } finally {
                withContext(NonCancellable) { endSession(isLatest = sessionJob === self) }
            }
        }
    }

    private fun disconnect() {
        val job = sessionJob
        if (job?.isActive != true) {
            stopSelf()
            return
        }
        lifecycleScope.launch {
            unkey()
            job.cancelAndJoin()
        }
    }

    /** Returns when the connection fails or ends; cancelling it disconnects. */
    private suspend fun runSession(profile: Profile, settings: AppSettings) {
        acquireLocks()
        sessionSampleRate = settings.sampleRate
        val connected = session.connect(
            host = profile.host,
            user = profile.username,
            pass = profileRepository.decryptPassword(profile).orEmpty(),
            sampleRate = settings.sampleRate,
            controlPort = profile.controlPort,
        ).isSuccess
        if (!connected) return
        profileRepository.updateLastConnected(profile.id)
        enterForeground("Connected to ${profile.name}")

        coroutineScope {
            civController.attach(
                civBytes = session.civCommands(),
                sender = { frame -> session.sendCiv(frame.bytes) },
                scope = this,
                civAddress = profile.civAddress,
            )
            civController.pollAll()
            startAudio(this, settings)
            launch { settingsRepository.settings.collect { audioCapture.setGainDb(it.micGainDb) } }
            launch { session.rxAudio().collect { recorder.onReceived(it) } }
            launch { pollRadio() }
            session.state.first { !it.isLive }
            unkey()
            // The collectors started above never finish on their own.
            coroutineContext[Job]?.children?.forEach { it.cancel() }
        }
    }

    private fun startAudio(scope: CoroutineScope, settings: AppSettings) {
        getSystemService(AudioManager::class.java).requestAudioFocus(focusRequest)
        if (settings.btRouting) btRouter.enable()
        audioPlayback.focusLost = false
        audioPlayback.start(scope, session.rxAudio(), settings.sampleRate, settings.jitterMs)
    }

    private suspend fun pollRadio() {
        var tick = 0
        while (true) {
            civController.pollMeters()
            if (tick++ % STATUS_POLL_EVERY == 0) civController.pollStatus()
            delay(METER_POLL_MS)
        }
    }

    private suspend fun endSession(isLatest: Boolean) {
        unkey()
        recorder.stop() // first: an unfinished file is lost if the system kills us during the logout
        session.disconnect()
        civController.detach()
        audioPlayback.stop()
        btRouter.disable()
        getSystemService(AudioManager::class.java).abandonAudioFocusRequest(focusRequest)
        releaseLocks()
        if (isLatest) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    // ── Transmitter ─────────────────────────────────────────────────────────
    private suspend fun key() = pttLock.withLock {
        if (transmitting || session.state.value !is SessionState.Streaming) return@withLock
        val settings = settingsRepository.settings.first()
        transmitting = true
        // Armed before keying, so there is no moment on air without it.
        txWatchdogJob = lifecycleScope.launch {
            delay(settings.maxTxSeconds * 1000L)
            unkey()
        }
        civController.setPtt(true)
        audioCapture.start(lifecycleScope, sessionSampleRate) {
            session.sendTxAudio(it)
            recorder.onTransmitted(it)
        }
        enterForeground("TRANSMITTING")
    }

    /**
     * Safe to call at any time. NonCancellable because callers may be cancelled part-way - including
     * the watchdog, which this function itself cancels - and the radio must still be unkeyed.
     */
    private suspend fun unkey() = withContext(NonCancellable) {
        pttLock.withLock {
            if (!transmitting) return@withLock
            // UDP may drop a packet; a lost "PTT off" would leave the radio on air.
            repeat(UNKEY_REPEATS) { i ->
                if (i > 0) delay(UNKEY_REPEAT_GAP_MS)
                civController.setPtt(false)
            }
            transmitting = false
            audioCapture.stop()
            txWatchdogJob?.cancel()
            txWatchdogJob = null
            if (session.state.value.isLive) enterForeground("Connected")
        }
    }

    /** Fires on incoming calls among other things: never keep transmitting through one. */
    private fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> audioPlayback.focusLost = false
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                audioPlayback.focusLost = true
                lifecycleScope.launch { unkey() }
            }
            AudioManager.AUDIOFOCUS_LOSS -> lifecycleScope.launch { unkey() }
        }
    }

    // ── Foreground state and locks ──────────────────────────────────────────
    private fun enterForeground(text: String) {
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        var type = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        // Android 14+ refuses the microphone type without the permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && micGranted) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(text), type)
        } catch (_: SecurityException) {
            // The microphone type also needs the app to be visible; if it isn't, only refresh the text.
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnect = PendingIntent.getService(
            this, 1, intent(this, ACTION_DISCONNECT), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_radio_notification)
            .setContentIntent(open)
            .addAction(0, "Disconnect", disconnect)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun acquireLocks() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IC705Remote:RadioSession")
            .also { it.acquire(4 * 60 * 60 * 1000L) } // max 4 h
        @Suppress("DEPRECATION") // the replacement mode only works while the screen is on
        wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "IC705Remote:RadioSession")
            .also { it.acquire() }
    }

    private fun releaseLocks() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wifiLock?.let { if (it.isHeld) it.release() }
        wifiLock = null
    }

    companion object {
        private const val ACTION_CONNECT = "com.neccit.ic705remote.CONNECT"
        private const val ACTION_DISCONNECT = "com.neccit.ic705remote.DISCONNECT"
        private const val ACTION_PTT_ON = "com.neccit.ic705remote.PTT_ON"
        private const val ACTION_PTT_OFF = "com.neccit.ic705remote.PTT_OFF"
        private const val ACTION_RECORD_ON = "com.neccit.ic705remote.RECORD_ON"
        private const val ACTION_RECORD_OFF = "com.neccit.ic705remote.RECORD_OFF"
        private const val EXTRA_PROFILE_ID = "profile_id"

        private fun intent(context: Context, action: String) =
            Intent(context, RadioService::class.java).setAction(action)

        fun connect(context: Context, profileId: Long) {
            context.startService(intent(context, ACTION_CONNECT).putExtra(EXTRA_PROFILE_ID, profileId))
        }

        /** Also aborts a connection attempt in progress. */
        fun disconnect(context: Context) {
            context.startService(intent(context, ACTION_DISCONNECT))
        }

        fun setRecording(context: Context, on: Boolean) {
            context.startService(intent(context, if (on) ACTION_RECORD_ON else ACTION_RECORD_OFF))
        }

        fun setPtt(context: Context, on: Boolean) {
            context.startService(intent(context, if (on) ACTION_PTT_ON else ACTION_PTT_OFF))
        }
    }
}

/** Connecting or connected. */
private val SessionState.isLive: Boolean
    get() = this !is SessionState.Idle && this !is SessionState.Error && this !is SessionState.Disconnecting
