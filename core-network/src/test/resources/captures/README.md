# Packet Captures

Place Wireshark/tcpdump captures here as `.pcap` or raw hex dump files for
protocol validation tests.

## Capture procedure

1. Enable Wireshark capture on your WiFi interface
2. Filter: `udp and (port 50001 or port 50002 or port 50003)`
3. Connect RS-BA1 or wfview to the IC-705
4. Save the capture to this directory

## Known packet signatures

### Are-You-There (16 bytes)
```
10 00 10 00 00 00 00 00  xx xx xx xx 00 00 00 00
```
- bytes [0-1]: 0x0010 = 16 (length)
- byte  [2]:   0x10 (ARE_YOU_THERE type)
- bytes [8-11]: sender ID derived from local IP

### Login response with token (20 bytes)
```
14 00 41 00 xx xx 00 00  yy yy yy yy zz zz zz zz  tt tt tt tt
```
- byte [2]: 0x41 (LOGIN_RESPONSE)
- bytes [16-19]: 4-byte session token (LE)
- 0xFFFFFFFE = wrong password
- 0x00000005 = already connected
