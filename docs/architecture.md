# IC-705 Remote - Architecture

## Module Dependency Graph

```mermaid
graph TD
    app --> core-network
    app --> core-civ
    app --> core-audio
    app --> data
    core-network --> core-civ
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
    participant Session as Ic705Session
    participant Net as core-network
    participant Radio as IC-705

    UI->>VM: setPtt(true)
    VM->>Svc: Intent(ACTION_PTT_ON)
    Svc->>Session: setPtt(true)
    Session->>Net: sendCiv(1C 00 01)
    Net->>Radio: UDP port 50002 DATA packet
    Radio-->>Net: CI-V ACK (FB)
    Net-->>Session: CivFrame emitted
    Session-->>VM: radioState.pttOn = true
    VM-->>UI: StateFlow update -> red PTT button
```

## Network Protocol State Machine

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Probing : connect()
    Probing --> LoggingIn : ARE_YOU_READY received
    LoggingIn --> TokenIssued : LOGIN_RESPONSE with valid token
    TokenIssued --> Connected : serial+audio ports authenticated
    Connected --> Streaming : audio + CI-V flows active
    Streaming --> Disconnecting : disconnect() or error
    Disconnecting --> Idle : cleanup complete
    Streaming --> Error : ping timeout / DISCONNECT pkt
    Error --> Idle : reconnect or dismiss
```

## Three UDP Channels

```
IC-705 IP:50001  ←→  ControlChannel  (login, ping, keepalive, retransmit)
IC-705 IP:50002  ←→  SerialChannel   (CI-V frames tunneled as DATA packets)
IC-705 IP:50003  ←→  AudioChannel    (PCM/uLaw frames, codec negotiation)
```

## Audio Path

```
Microphone
  └─ AudioRecord (VOICE_COMMUNICATION, AEC+NS)
       └─ AudioCapture.frames (SharedFlow<ShortArray>)
            └─ RadioService (forwards to session when PTT on)
                 └─ Ic705Session.sendTxAudio()
                      └─ AudioChannel.sendTxAudio()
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

Icom's login protocol XORs each byte of the password with the corresponding
byte of the key string `"WLANVOICE-VS-REM"` (16 bytes). Passwords longer than
16 characters are truncated; shorter passwords are zero-padded after scrambling.

## TX Safety Watchdog

`RadioService` starts a coroutine timer on every PTT-down event. If the timer
fires (default 180 s, per FCC §97.213), it calls `onPttUp()` regardless of UI
state. The timer is cancelled on every legitimate PTT-up (button release, audio
focus loss, incoming call, connection loss).
