package com.neccit.ic705remote.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.repository.ProfileRepository
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.network.protocol.buildAreYouTherePkt
import com.neccit.ic705remote.network.protocol.toIcomPacket
import com.neccit.ic705remote.service.RadioService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import javax.inject.Inject

@HiltViewModel
class ConnectionViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val session: Ic705Session,
) : ViewModel() {

    val profiles: StateFlow<List<Profile>> = profileRepository.getAllProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessionState: StateFlow<SessionState> = session.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Idle)

    private val _errorMessage = MutableStateFlow("")
    val errorMessage: StateFlow<String> = _errorMessage.asStateFlow()

    private val _discoveredHosts = MutableStateFlow<List<String>>(emptyList())
    val discoveredHosts: StateFlow<List<String>> = _discoveredHosts.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    fun connectToProfile(profile: Profile, service: RadioService) {
        val plainPass = profileRepository.decryptPassword(profile)
        val intent = Intent(service, RadioService::class.java).apply {
            action = RadioService.ACTION_CONNECT
            putExtra(RadioService.EXTRA_HOST, profile.host)
            putExtra(RadioService.EXTRA_USER, profile.username)
            putExtra(RadioService.EXTRA_PASS, plainPass)
            putExtra(RadioService.EXTRA_PROFILE_ID, profile.id)
            putExtra(RadioService.EXTRA_CIV_ADDR, profile.civAddress)
        }
        service.startService(intent)
        viewModelScope.launch {
            profileRepository.updateLastConnected(profile.id)
        }
    }

    fun disconnect(service: RadioService) {
        val intent = Intent(service, RadioService::class.java).apply {
            action = RadioService.ACTION_DISCONNECT
        }
        service.startService(intent)
    }

    fun saveProfile(name: String, host: String, user: String, pass: String, model: String = "IC-705", civAddress: Int = 0xA4) {
        val trimName = name.trim()
        val trimHost = host.trim()
        val trimUser = user.trim()

        if (trimName.isEmpty()) {
            _errorMessage.value = "Profile name cannot be empty"
            return
        }
        if (trimHost.isEmpty()) {
            _errorMessage.value = "Host/IP cannot be empty"
            return
        }
        if (trimUser.isEmpty()) {
            _errorMessage.value = "Username cannot be empty"
            return
        }

        viewModelScope.launch {
            val profile = Profile(
                name = trimName,
                host = trimHost,
                username = trimUser,
                encryptedPassword = pass, // ProfileRepository.save() encrypts it
                model = model,
                civAddress = civAddress,
            )
            profileRepository.save(profile)
            _errorMessage.value = ""
        }
    }

    fun deleteProfile(profile: Profile) {
        viewModelScope.launch {
            profileRepository.delete(profile)
        }
    }

    fun discoverRadios(@Suppress("UNUSED_PARAMETER") context: Context) {
        if (_isDiscovering.value) return
        _isDiscovering.value = true
        _discoveredHosts.value = emptyList()

        viewModelScope.launch(Dispatchers.IO) {
            val found = mutableListOf<String>()
            try {
                val socket = DatagramSocket().also { s ->
                    s.broadcast = true
                    s.soTimeout = 500
                }
                // Send proper Icom ARE_YOU_THERE binary packet to broadcast
                val pkt = buildAreYouTherePkt(senderId = 0, seq = 0)
                val bytes = pkt.toBytes()
                val broadcastAddr = InetAddress.getByName("255.255.255.255")
                socket.send(DatagramPacket(bytes, bytes.size, broadcastAddr, 50001))

                val buf = ByteArray(256)
                val deadline = System.currentTimeMillis() + 3000L
                while (System.currentTimeMillis() < deadline) {
                    try {
                        socket.soTimeout = (deadline - System.currentTimeMillis()).toInt().coerceAtLeast(100)
                        val recv = DatagramPacket(buf, buf.size)
                        socket.receive(recv)
                        val host = recv.address.hostAddress ?: continue
                        val inPkt = buf.copyOf(recv.length).toIcomPacket()
                        // Accept ARE_YOU_READY or any valid Icom packet on this port
                        if (inPkt != null && !found.contains(host)) {
                            found.add(host)
                            withContext(Dispatchers.Main) {
                                _discoveredHosts.value = found.toList()
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        // keep looping until deadline
                    }
                }
                socket.close()
            } catch (e: Exception) {
                _errorMessage.value = "Discovery failed: ${e.message}"
            } finally {
                withContext(Dispatchers.Main) {
                    _isDiscovering.value = false
                }
            }
        }
    }

    fun clearError() {
        _errorMessage.value = ""
    }
}
