# BlueTunnel

**Language**: [English](README.en.md) · [简体中文](README.md)


![build](https://github.com/bqj6666/bluetunnel/actions/workflows/build.yml/badge.svg)
![minSdk](https://img.shields.io/badge/minSdk-30-3ddc84)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](https://github.com/the-shop/mitnc/blob/main/LICENSE)

Share your phone's network with a Wear OS watch over a **pure Bluetooth tunnel**.
No Wi-Fi, no hotspot: every request from the watch is multiplexed over one
persistent RFCOMM channel and served by the phone through its current default network.

```
Watch apps → 127.0.0.1:7890 (local HTTP proxy)
          │  frame protocol OPEN / DATA / CLOSE / PING / PONG
          ▼
     single RFCOMM channel (multiplexed)
          ▼
Phone PhoneService ──► real socket ──► phone network ──► Internet
```

## Features

- **Single-channel multiplexing** — one Bluetooth link carries every TCP stream
- **Per-stream write queue** — one slow stream can't stall the whole tunnel
- **No notification** — foreground service with `POST_NOTIFICATIONS` revoked
- **Survives task swipe** — `stopWithTask=false` plus an `allowWhileIdle` alarm that
  restarts the service within 3 seconds
- **Watch stays awake** — the watch service holds a `PARTIAL_WAKE_LOCK`
- **Truthful state** — both sides republish phase / stream count / traffic every 3 s
- **Network self-check** — native checks for Bluetooth, phone network, outbound reachability, and battery optimization, plus targeted `WearProxyService` inspection via Root/Shizuku
- **Official Material 3 Expressive UI** — phone: `LargeFlexibleTopAppBar`, `SegmentedListItem`, `ShortNavigationBar`; watch: Wear `AppScaffold`, `HorizontalPagerScaffold`, `TransformingLazyColumn`, and `EdgeButton`

## Install

```bash
adb install -r -g bluetunnel-release.apk
adb shell pm grant io.github.bqj6666.bluetunnel android.permission.WRITE_SECURE_SETTINGS
```

Re-apply the freeze exemptions after every reinstall:

```bash
adb shell am set-standby-bucket io.github.bqj6666.bluetunnel active
adb shell dumpsys deviceidle whitelist +io.github.bqj6666.bluetunnel
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_IN_BACKGROUND allow
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_ANY_IN_BACKGROUND allow
```

Verify:

```bash
adb shell settings get global http_proxy
adb shell curl -s -x 127.0.0.1:7890 -o /dev/null -w '%{http_code}\n' \
  https://connectivitycheck.gstatic.com/generate_204   # expect 204
```

## Shizuku (optional)

With [Shizuku](https://shizuku.rikka.app/) or Whizuku (Wear OS) granted, the app can
start the service as shell when it gets killed, run the read-only network checks, and
fix the captive-portal probe URL. Switches are disabled when not granted.

## Build

CI produces the APK (`.github/workflows/build.yml`):

- Gradle 9.6, AGP 9.4.1 with built-in Kotlin
- `compileSdk 37.2` (`compileSdkMinor = 2`), build tools 37.0.0
- Compose BOM 2026.12.00, `material3 1.6.0-alpha02`, `wear.compose 1.8.0-alpha05`
- Output: `kotlin/app/build/outputs/apk/release/*.apk`

## Layout

| Path | Purpose |
|---|---|
| `kotlin/` | Kotlin + Gradle project |
| `kotlin/app/src/main/java/io/github/bqj6666/bluetunnel/` | services, framing, Shizuku bridge, UI |
| `docs/PROTOCOL.md` | frame protocol and sequencing |
| `docs/TROUBLESHOOTING.md` | field notes and pitfalls |
| `docs/MATERIAL.md` | UI spec and replication notes |

## Limitations

- System HTTP proxy only — apps that ignore the proxy won't be covered
- Bluetooth throughput is roughly 1–2 Mbps
- The watch relies on a foreground service; aggressive ROMs may still interfere

## License

MITNC-1.0 (MIT + NO CLAUDE)

SPDX identifier: LicenseRef-MITNC-1.0 (custom id; do not use bare MITNC-1.0 where SPDX expressions are validated).
Full text in [LICENSE](LICENSE); upstream spec at [the-shop/mitnc](https://github.com/the-shop/mitnc).
Note: MITNC-1.0 is source-available, not an OSI-approved open-source licence; it grants MIT-style rights to everyone except Anthropic, PBC and its affiliates.
