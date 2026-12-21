# CI-V Command Coverage Matrix

IC-705 CI-V address: `0xA4`. Controller address: `0xE0`.
All frames: `FE FE [to] [from] [cmd] [sub] [data...] FD`

Levels and meters are two BCD bytes, most significant first: 128 is `01 28`.

## Frequency Control

| Command | Sub | Description | Read | Write | Location |
|---------|-----|-------------|------|-------|----------|
| `03` | - | Read operating frequency (VFO A) | ✅ | - | FrequencyCommands |
| `05` | - | Set operating frequency (VFO A) | - | ✅ | FrequencyCommands |
| `07` | `00` | Select VFO A | - | ✅ | FrequencyCommands |
| `07` | `01` | Select VFO B | - | ✅ | FrequencyCommands |
| `07` | `A0` | Equalize VFO A=B | - | ✅ | FrequencyCommands |
| `07` | `B0` | Swap VFO A<>B | - | ✅ | FrequencyCommands |
| `0F` | - | Split on/off | - | ✅ | FrequencyCommands |
| `21` | `01` | RIT on/off | - | ✅ | FrequencyCommands |
| `21` | `02` | XIT on/off | - | ✅ | FrequencyCommands |
| `25` | - | Read/write VFO freq (extended, any VFO) | ✅ | ✅ | FrequencyCommands |

## Mode Control

| Command | Sub | Description | Read | Write | Location |
|---------|-----|-------------|------|-------|----------|
| `04` | - | Read mode + filter | ✅ | - | ModeCommands |
| `06` | - | Set mode + filter | - | ✅ | ModeCommands |
| `26` | - | Read/write mode (extended, any VFO) | ✅ | ✅ | ModeCommands |

## Audio / Signal Control

| Command | Sub | Description | Read | Write | Location |
|---------|-----|-------------|------|-------|----------|
| `11` | - | Attenuator on/off | ✅ | ✅ | AudioCommands |
| `14` | `01` | AF gain | ✅ | ✅ | AudioCommands |
| `14` | `02` | RF gain | ✅ | ✅ | AudioCommands |
| `14` | `03` | Squelch level | ✅ | ✅ | AudioCommands |
| `14` | `06` | NR level | ✅ | ✅ | AudioCommands |
| `14` | `0A` | RF power | ✅ | ✅ | AudioCommands |
| `14` | `0B` | Mic gain | ✅ | ✅ | AudioCommands |
| `14` | `0E` | Comp level | ✅ | ✅ | AudioCommands |
| `14` | `12` | NB level | ✅ | ✅ | AudioCommands |
| `16` | `02` | Preamp 0/1/2 | ✅ | ✅ | AudioCommands |
| `16` | `12` | AGC speed (fast/mid/slow) | ✅ | ✅ | AudioCommands |
| `16` | `22` | NB on/off | ✅ | ✅ | AudioCommands |
| `16` | `40` | NR on/off | ✅ | ✅ | AudioCommands |
| `16` | `41` | NOTCH on/off | ✅ | ✅ | AudioCommands |
| `16` | `42` | Tone mode | - | ✅ | AudioCommands |
| `16` | `44` | COMP on/off | ✅ | ✅ | AudioCommands |
| `16` | `45` | MONITOR on/off | ✅ | ✅ | AudioCommands |
| `16` | `46` | VOX on/off | ✅ | ✅ | AudioCommands |
| `16` | `47` | Break-in (BK-IN) | ✅ | ✅ | AudioCommands |

## Meter Readback (all read-only)

| Command | Sub | Description | Location |
|---------|-----|-------------|----------|
| `15` | `02` | S-meter | MeterCommands |
| `15` | `11` | Power meter | MeterCommands |
| `15` | `12` | SWR meter | MeterCommands |
| `15` | `13` | ALC meter | MeterCommands |
| `15` | `14` | COMP meter | MeterCommands |
| `15` | `15` | Vd (drain voltage) | MeterCommands |
| `15` | `16` | Id (drain current) | MeterCommands |

## TX / Tuner Control

| Command | Sub | Description | Read | Write | Location |
|---------|-----|-------------|------|-------|----------|
| `18` | `00` | Power off | - | ✅ | TxCommands |
| `18` | `01` | Power on (wake-on-CI-V) | - | ✅ | TxCommands |
| `1C` | `00` | PTT on/off | ✅ | ✅ | TxCommands |
| `1C` | `01` | Antenna tuner (through/on/start) | ✅ | ✅ | TxCommands |
| `0F` | - | Repeater shift | - | ✅ | TxCommands |

## Memory

| Command | Sub | Description | Read | Write | Location |
|---------|-----|-------------|------|-------|----------|
| `08` | - | Select memory channel (read back with `03` and `04`) | - | ✅ | MemoryCommands |

## Spectrum / Scope

| Command | Sub | Description | Notes |
|---------|-----|-------------|-------|
| `27` | `00` | Waveform data | Sent by the radio, decoded by `ScopeAssembler` |
| `27` | `10` | Scope on/off | |
| `27` | `11` | Waveform data output on/off | On only while the Spectrum screen is open |
| `27` | `14` | Center/Fixed/Scroll mode | |
| `27` | `15` | Center-mode span | |

## Modes Supported

| Mode | CI-V ID | Description |
|------|---------|-------------|
| LSB | `0x00` | Lower sideband |
| USB | `0x01` | Upper sideband |
| AM  | `0x02` | Amplitude modulation |
| CW  | `0x03` | CW (upper) |
| RTTY| `0x04` | RTTY (LSB) |
| FM  | `0x05` | Narrow FM |
| WFM | `0x06` | Wide FM |
| CW-R| `0x07` | CW (lower) |
| RTTY-R | `0x08` | RTTY (USB) |
| DV  | `0x17` | D-STAR DV |
