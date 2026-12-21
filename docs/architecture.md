# IC-705 Remote - Architecture

## Module Dependency Graph

```mermaid
graph TD
    app --> core-network
    app --> core-civ
    app --> core-audio
    app --> data
```

## Module Responsibilities

| Module | Responsibility |
|--------|---------------|
| `:core-network` | IC-705 UDP protocol: login, ping, retransmit, session state |
| `:core-civ` | CI-V frame encode/decode, typed command catalog, radio state |
| `:core-audio` | AudioRecord capture, AudioTrack playback, jitter buffer, BT routing |
| `:data` | Room database (profiles, memory channels, QSO log), repositories |
| `:app` | Compose UI, ViewModels, DI (Hilt), foreground service, navigation |

## Runtime Data Flow

```mermaid
sequenceDiagram
    participant UI as Compose UI
    participant VM as ViewModel
    participant Svc as RadioService
    participant Civ as CivController
    participant Session as Ic705Session
    participant Net as core-network
    participant Radio as IC-705

    UI->>VM: setPtt(true)
    VM->>Svc: Intent(ACTION_PTT_ON)
    Svc->>Civ: setPtt(true)
    Civ-->>VM: radioState.pttOn = true (optimistic)
    Civ->>Session: sendCiv(1C 00 01)
    Session->>Net: tracked DATA packet
    Net->>Radio: UDP port 50002 DATA packet
    Radio-->>Net: CI-V ACK (FB)
    Net-->>Civ: CI-V frames
    Civ-->>UI: periodic readback corrects the state
```

## Network Protocol State Machine

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Probing : connect()
    Probing --> LoggingIn : ARE_YOU_READY received
    LoggingIn --> TokenIssued : LOGIN_RESPONSE with valid token
    TokenIssued --> Streaming : serial and audio ports open
    Streaming --> Disconnecting : disconnect() or error
    Disconnecting --> Idle : cleanup complete
    Streaming --> Error : 15 s of silence / DISCONNECT pkt
    Error --> Idle : reconnect or dismiss
```

## Three UDP Channels

```
IC-705 IP:50001  ←→  ControlChannel  (login, ping, keepalive, retransmit)
IC-705 IP:50002  ←→  SerialChannel   (CI-V frames tunneled as DATA packets)
IC-705 IP:50003  ←→  AudioChannel    (16-bit PCM frames)
```

All three share `PacketStream`: outgoing packets are numbered and kept for retransmission, pings use
their own numbering, and the radio's ping and retransmit requests are answered on every port.

Each stream gets a new client id for every connection, built from our address and the local port. The
control channel renews the login token every 60 s. Logging out deletes the token, waits for the
radio's confirmation and then ends each stream with a packet numbered 0. If that never happens, for
example because the app was killed, `SessionTrace` lets the next connection log the old one out first.

## Audio Path

```
Microphone
  └─ AudioRecord (VOICE_COMMUNICATION: platform AEC+NS), running only while PTT is on
       └─ Ic705Session.sendTxAudio()
            └─ UDP port 50003 → IC-705

IC-705 → UDP port 50003
  └─ AudioChannel.rxAudio (SharedFlow<ByteArray>)
       └─ AudioPlayback (JitterBuffer → AudioTrack VOICE_COMMUNICATION)
            └─ Speaker / BT SCO headset
```

## CI-V Address Scheme

| Address | Meaning |
|---------|---------|
| `0xA4`  | IC-705 radio address (default) |
| `0xE0`  | Controller (our app) address |
| `0x00`  | Broadcast (all radios) |

## Password Scrambling

User name and password are truncated to 16 bytes and each byte is mapped, together with its position,
through a fixed substitution table (`passCode()` in `IcomPacket.kt`). This is obfuscation, not encryption.

## TX Safety

`RadioService` owns the transmitter; key and unkey are serialised by a mutex. PTT is released by the
button, the watchdog (default 180 s, configurable), loss of audio focus such as an incoming call,
leaving the control screen, disconnecting, or losing the link. Removing the app from recents
disconnects; pressing Home or turning the screen off keeps the session running.
"PTT off" is sent three times because UDP may drop a packet, and `unkey()` runs `NonCancellable`, so
cancelling its caller cannot leave the radio on air.
