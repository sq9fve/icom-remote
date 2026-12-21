package com.neccit.ic705remote.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.repository.ProfileRepository
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.network.protocol.DEFAULT_CONTROL_PORT
import com.neccit.ic705remote.network.protocol.buildAreYouTherePkt
import com.neccit.ic705remote.network.protocol.toIcomPacket
import com.neccit.ic705remote.service.RadioService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import javax.inject.Inject

private const val DISCOVERY_ROUNDS = 3
private const val DISCOVERY_ROUND_MS = 1000L

@HiltViewModel
class ConnectionViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileRepository: ProfileRepository,
    session: Ic705Session,
) : ViewModel() {

    /** Null until loaded, so the empty state doesn't flash on start. */
    val profiles: StateFlow<List<Profile>?> = profileRepository.getAllProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sessionState: StateFlow<SessionState> = session.state

    private val _errorMessage = MutableStateFlow("")
    val errorMessage: StateFlow<String> = _errorMessage.asStateFlow()

    private val _discoveredHosts = MutableStateFlow<List<String>>(emptyList())
    val discoveredHosts: StateFlow<List<String>> = _discoveredHosts.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    fun connect(profile: Profile) {
        viewModelScope.launch {
            val password = withContext(Dispatchers.IO) { profileRepository.decryptPassword(profile) }
            if (password == null) {
                _errorMessage.value = "The saved password can't be read. Edit the profile and enter it again."
            } else {
                RadioService.connect(context, profile.id)
            }
        }
    }

    fun disconnect() = RadioService.disconnect(context)

    /** Creates the profile if its id is 0. A null [password] keeps the stored one. */
    fun saveProfile(profile: Profile, password: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (profile.id == 0L) profileRepository.create(profile, password.orEmpty())
                else profileRepository.update(profile, password)
            } catch (e: GeneralSecurityException) {
                _errorMessage.value = "Couldn't encrypt the password, so the profile was not saved: ${e.message}"
            }
        }
    }

    fun deleteProfile(profile: Profile) {
        viewModelScope.launch { profileRepository.delete(profile) }
    }

    fun discoverRadios() {
        if (_isDiscovering.value) return
        _isDiscovering.value = true
        _discoveredHosts.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                DatagramSocket().use { socket -> broadcastAndListen(socket) }
            } catch (e: IOException) {
                _errorMessage.value = "Discovery failed: ${e.message}"
            } finally {
                _isDiscovering.value = false
            }
        }
    }

    private fun broadcastAndListen(socket: DatagramSocket) {
        socket.broadcast = true
        val probe = buildAreYouTherePkt(senderId = 0, seq = 0).toBytes()
        val target = InetAddress.getByName("255.255.255.255")
        val reply = DatagramPacket(ByteArray(256), 256)
        repeat(DISCOVERY_ROUNDS) {
            socket.send(DatagramPacket(probe, probe.size, target, DEFAULT_CONTROL_PORT))
            val deadline = System.nanoTime() + DISCOVERY_ROUND_MS * 1_000_000
            while (true) {
                val leftMs = (deadline - System.nanoTime()) / 1_000_000
                if (leftMs <= 0) break
                socket.soTimeout = leftMs.toInt()
                reply.length = 256
                try { socket.receive(reply) } catch (_: SocketTimeoutException) { break }
                val host = reply.address.hostAddress ?: continue
                if (reply.data.copyOf(reply.length).toIcomPacket() == null) continue
                _discoveredHosts.update { if (host in it) it else it + host }
            }
        }
    }

    fun clearError() {
        _errorMessage.value = ""
    }
}
