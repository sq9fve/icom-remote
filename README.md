# IC-705 Remote

Full remote control of the Icom IC-705 transceiver over WiFi, including bi-directional audio
with PTT. Native Android, Jetpack Compose, Material 3.

## Features

- Full RS-BA1-style remote control over the IC-705 network protocol (UDP ports 50001/50002/50003)
- Bi-directional audio: mic capture with AEC/NS → radio TX; radio RX → speaker/BT headset
- Adaptive jitter buffer (20-300 ms, default 60 ms)
- 16-bit LPCM audio at 8/16/24/48 kHz
- CI-V control with readback: frequency, mode, filter, levels, functions, meters, memories, tuner, scope
- Spectrum/waterfall display (CI-V 0x27 scope data stream)
- QSO log with ADIF export
- Memory channel list with JSON import/export and sync-from-radio
- Saved radio profiles with Keystore-backed encrypted passwords
- Radio auto-discovery (subnet broadcast)
- Foreground service: survives screen-off, handles audio focus, auto-unkey on call
- TX watchdog: hard unkey after 180 s (FCC §97.213, configurable)
- PTT by hold, toggle or volume key
- Bluetooth headset routing
- Color themes: green, hacker, radio blue, amber, cyber, night red, Material You; dark, light or system

## IC-705 Setup

### Radio configuration

1. **MENU → SET → Network** → enable **Network** and set:
   - Network Control: **ON**
   - Network User 1: set **User Name** and **Password** (max 16 chars each)
   - Control Port (UDP): **50001** (default)
   - Serial Port (UDP): **50002** (default)
   - Audio Port (UDP): **50003** (default)

2. Choose **AP mode** or **Station mode**:
   - **AP mode**: IC-705 creates its own WiFi network (`IC-705-XXXXX`). Connect your phone to that network. Radio IP is `192.168.59.1`.
   - **Station mode**: Connect IC-705 to your home WiFi. Find the IP address in MENU → SET → Network → DHCP Info.

3. On the radio: **MENU → SET → Network → Remote Control → ON**

### App setup

1. Open the app → tap **+** to add a profile
2. Enter the radio IP, username, and password you set above
3. Tap **Connect**

## Troubleshooting

| Error | Cause | Fix |
|-------|-------|-----|
| Wrong username or password | Network user mismatch | Check MENU → SET → Network → Network User |
| Radio is in use by another client | Another client is already connected | Disconnect RS-BA1 / wfview first; the IC-705 only allows one control connection at a time |
| Radio did not respond | Radio not reachable | Ping the radio IP; check WiFi band (radio is 2.4 GHz only in AP mode) |
| Choppy audio | Network jitter | Raise Jitter buffer in Settings, then reconnect |
| No S-meter updates | CI-V serial channel not authenticated | Check serial port (50002) is not blocked by firewall |

## Permissions

| Permission | Why |
|-----------|-----|
| `RECORD_AUDIO` | Microphone capture for TX audio |
| `INTERNET` | UDP sockets to the radio |
| `ACCESS_WIFI_STATE` | Detect WiFi interface for sender ID |
| `CHANGE_WIFI_MULTICAST_STATE` | Discovery broadcast |
| `FOREGROUND_SERVICE_MICROPHONE` | Keep mic capture alive while screen is off |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Maintain radio connection while screen is off |
| `POST_NOTIFICATIONS` | Persistent notification while connected |
| `MODIFY_AUDIO_SETTINGS` | Route audio to a Bluetooth headset |
| `WAKE_LOCK` | Partial wake lock during active session |

## Architecture

See [docs/architecture.md](docs/architecture.md) for module diagram and data flow.
See [docs/civ-coverage.md](docs/civ-coverage.md) for full CI-V command matrix.

## Building

```bash
./gradlew assembleDebug          # APK
./gradlew testDebugUnitTest      # unit tests
```

Requires Android Studio Hedgehog or newer, or a standalone Android SDK with NDK.
The project uses Gradle 8.7 + AGP 8.4.2 + Kotlin 2.0.

> **Note:** Building on the Windows filesystem via WSL (`/mnt/c/`) is significantly slower
> than building on the Linux filesystem (`~/`). Copy the project to your Linux home directory
> for faster incremental builds.

## License

MIT — see [LICENSE](LICENSE)

## Acknowledgements

Protocol research and reference implementations:
- [FT8CN](https://github.com/N0BOY/FT8CN) (MIT) — IC-705 network handshake reference
- [kappanhang](https://github.com/nonoo/kappanhang) (MIT) — Icom UDP protocol documentation
- [wfview](https://gitlab.com/wfview/wfview) (GPL-3.0) — RS-BA1 protocol analysis
