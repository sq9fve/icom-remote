# IC-705 Remote

Android app that controls an Icom IC-705 over Wi-Fi: tuning, live spectrum, receive audio and
push-to-talk. It connects straight to the radio's built-in network server, so no PC is needed.

![Control screen on a tablet: 20 m band with live spectrum and waterfall](docs/screenshots/screenshot1.png)

## Features

**Operating**
- Frequency, mode, filter, VFO A/B, split, band selection and a tuning ruler with 10 Hz to 1 MHz steps
- Live spectrum and waterfall from the radio; tap to tune
- S-meter, plus power, SWR, ALC and compression while transmitting
- NB, NR, notch, compressor, VOX, monitor, break-in, attenuator, preamp, AGC and all main levels
- Memory channels read from the radio, with JSON import and export
- QSO log filled in from the radio, with ADIF export

**Audio and transmitting**
- Receive and microphone audio at 8, 16, 24 or 48 kHz, with an adaptive jitter buffer
- Adjustable microphone gain, from -20 to +20 dB
- One-tap recording of both sides of a contact to an M4A file, about 15 MB per hour
- PTT by holding, toggling or a volume key; optional Bluetooth headset
- PTT is released automatically after a time limit (180 s by default), on an incoming call, when the
  link is lost and when the app is closed

**App**
- Tablet layout without scrolling, and a single-column phone layout
- Color themes: Green, Hacker, Graphite, Radio blue, Amber, Cyber, Night red and Material You
- Finds radios on the local network; passwords are encrypted with the Android Keystore

## Requirements

- Android 9 or newer
- An IC-705 with its network server turned on

The app is written for the IC-705. Other Icom radios with a built-in network server, such as the
IC-9700 or IC-7610, use the same protocol and may work for basic operation, but this is untested.
Radios without one, such as the original IC-7300, cannot be reached directly even though they appear
in the model list.

## Installing

Download the APK from the [latest release](../../releases/latest) and open it on the phone or tablet.
Android will ask you to allow installation from that source.

## Setting up the radio

Menu names can differ slightly between firmware versions.

1. In **MENU → SET → WLAN Set**, choose how to connect:
   - **Access Point**: the radio creates its own Wi-Fi network. Its address is `192.168.59.1`.
   - **Station**: the radio joins your Wi-Fi. Read its address from the same menu.
2. In **Remote Settings**, turn **Network Control** on and set a user name and password of up to
   16 characters each.
3. Leave the ports at their defaults: 50001 (control), 50002 (CI-V) and 50003 (audio), all UDP.

## Connecting

1. Connect the phone or tablet to the same network as the radio.
2. Tap **Add radio** and enter the address, user name and password. The search icon finds radios on
   the network for you.
3. Tap **Connect**.

Make your first transmission into a dummy load at low power, and check that the radio returns to
receive when you release PTT.

**DISCONNECT**, **EXIT** and removing the app from recents all end the session. Pressing Home or
turning the screen off keeps it running; use the notification to disconnect.

## Recording

**REC** records what you hear and, while you transmit, your own microphone. MUTE does not affect it.
Files are named after the time, frequency and mode, for example `2026-12-21_1218_14172.4_USB.m4a`:

| Android | Folder |
|---|---|
| 12 and newer | `Recordings/Icom Remote` |
| 10 and 11 | `Music/Icom Remote` |
| 9 | the app's own folder, which is deleted when the app is uninstalled |

Recording stops by itself when the session ends. If Android kills the app in the middle, that file
is lost.

## Troubleshooting

| Message or symptom | What to do |
|---|---|
| Radio did not respond | Check the address and that both devices are on the same network. If it worked a moment ago, the radio may still hold the previous session: wait a minute or restart it. |
| Wrong username or password | Compare with the network user set on the radio. |
| Radio is in use by another client | Close RS-BA1, wfview or another copy of this app. The radio accepts one client at a time. |
| Choppy audio | Raise **Jitter buffer** in Settings, then reconnect. |
| TUNE reports no match | It starts an external antenna tuner, such as the AH-705. The IC-705 has none built in. |
| No microphone audio | Allow microphone access for the app in Android settings. |
| Weak or distorted transmit audio | Adjust **Microphone gain** in Settings, then the MIC level on the LEVELS tab. |

To see each connection step:

```bash
adb logcat -v time IC705:D AndroidRuntime:E *:S
```

The log contains network addresses but no passwords or session tokens.

## Building

Requires JDK 17 and the Android SDK (platform 35).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests, including a simulated radio
./gradlew lintDebug
```

Debug builds are signed with the building machine's own debug key. Android refuses to update an
installed app with a build from another machine, and uninstalling erases profiles, memories and the
log, so export those first.

## Project structure

| Module | Contents |
|---|---|
| `app` | Compose UI, view models, and the foreground service that owns the session and PTT |
| `core-network` | Icom UDP protocol: login, keepalive, retransmission |
| `core-civ` | CI-V commands, parsing, radio state and scope decoding |
| `core-audio` | Capture, playback, jitter buffer and Bluetooth routing |
| `data` | Profiles, memories and the QSO log |

More detail: [architecture](docs/architecture.md) and [CI-V command coverage](docs/civ-coverage.md).

## License and credits

[MIT](LICENSE). The frequency display uses the Oxanium font under the
[SIL Open Font License](docs/licenses/Oxanium-OFL.txt).

Icom does not document the network protocol. This app builds on what these projects worked out:
[FT8CN](https://github.com/N0BOY/FT8CN), [kappanhang](https://github.com/nonoo/kappanhang) and
[wfview](https://gitlab.com/wfview/wfview).

Not affiliated with Icom Inc.
