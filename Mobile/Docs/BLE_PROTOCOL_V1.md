# OV-Watch BLE SPP Protocol (Firmware V2.4.x)

This document describes the current text protocol already implemented in firmware:

- `Software/OV_Watch/User/Tasks/Src/user_MessageSendTask.c`

The watch uses classic Bluetooth SPP over UART bridge (KT63xx module).

## 1) Transport

- Link type: Classic Bluetooth SPP (RFCOMM)
- UART side in firmware: `115200, 8N1`
- Frame end: `\r\n`
- RX command length limit on watch: `<= 24` chars payload buffer (`BLE_RX_MAX_LEN = 24`)

## 2) App -> Watch Commands

### Basic

- `OV`
  - Reply: `OK`

- `OV+VERSION`
  - Reply: `VERSION=V<major>.<minor>.<patch>`

### Data

- `OV+GET` or `OV+SEND`
  - Reply: one `OV+DATA=...` frame

- `OV+SUB=1`
  - Reply: `SUB=1`
  - Effect: periodic data push enabled (`2s` period)

- `OV+SUB=0`
  - Reply: `SUB=0`
  - Effect: periodic data push disabled

### Fall detect

- `OV+FALLEN=1`
  - Reply: `FALLEN=1`
  - Effect: enable fall detection

- `OV+FALLEN=0`
  - Reply: `FALLEN=0`
  - Effect: disable fall detection

- `OV+ACKFALL`
  - Reply: `FALL=0`
  - Effect: clear current fall alert state

### Time sync

- `OV+ST=YYYYMMDDHHMMSS`
  - Example: `OV+ST=20260303143010`
  - Reply on success: `TIMESETOK`
  - Reply on invalid value: `TIMESETERR`
  - Reply when disabled in UI setting: `TIMESETDISABLED`

## 3) Watch -> App Frames

### Data frame

```
OV+DATA=20YYMMDDHHMMSS,BAT=<u8>,T=<i8>,H=<i8>,HR=<u8>,SPO2=<u8>,STEP=<u16>,WRIST=<u8>,FALL=<u8>,FEN=<u8>
```

Example:

```
OV+DATA=20260303142309,BAT=86,T=25,H=61,HR=78,SPO2=98,STEP=1234,WRIST=1,FALL=0,FEN=1
```

Field meaning:

- `BAT`: battery percent
- `T`: temperature (C)
- `H`: humidity (%)
- `HR`: heart rate
- `SPO2`: blood oxygen
- `STEP`: pedometer count
- `WRIST`: wrist state (1 up, 0 down)
- `FALL`: fall alert active (1/0)
- `FEN`: fall detect enable flag (1/0)

### Fall event frame

```
OV+FALL=20YYMMDDHHMMSS,STEP=<u16>
```

Example:

```
OV+FALL=20260303142410,STEP=1241
```

## 4) Other replies

- `ERR`: unknown command
- `RecStr:<cmd>`: debug echo from firmware

## 5) Notes for app implementation

- Always send commands with `\r\n`.
- Parse stream by line (`\r\n` split).
- Keep parser tolerant to extra debug lines.
- On connection:
  1. send `OV`
  2. send `OV+VERSION`
  3. send `OV+SUB=1`
- On app exit/disconnect:
  - send `OV+SUB=0`
