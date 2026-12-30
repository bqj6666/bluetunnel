# BlueTunnel

**语言**：[简体中文](README.md) · [English](README.en.md)


[![build](https://github.com/bqj6666/bluetunnel/actions/workflows/build.yml/badge.svg)](https://github.com/bqj6666/bluetunnel/actions/workflows/build.yml)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](https://github.com/the-shop/mitnc/blob/main/LICENSE)
![minSdk](https://img.shields.io/badge/minSdk-30-3ddc84)
![targetSdk](https://img.shields.io/badge/targetSdk-35-3ddc84)

把手机网络借给 Wear OS 手表用的**纯蓝牙隧道**。手表不需要 Wi-Fi、不需要热点，
所有流量通过一条常驻 RFCOMM 通道多路复用到手机，由手机通过自身当前默认网络出网。

```
手表应用 → 127.0.0.1:7890（本地 HTTP 代理）
        │  帧协议 OPEN / DATA / CLOSE / PING / PONG
        ▼
   RFCOMM 单通道（多路复用）
        ▼
手机 PhoneService ──► 真实 socket ──► 手机网络 ──► Internet
```

## 功能

- **单通道多路复用**：一条蓝牙连接承载所有 TCP 流，不受 RFCOMM 通道数限制
- **每流独立写队列**：一条慢流不阻塞整条通道（修过 40 秒级延迟的真 bug）
- **无通知**：前台服务 + 撤销 `POST_NOTIFICATIONS`，实测无通知且不被回收
- **划掉后台自愈**：`stopWithTask=false` + `onTaskRemoved` 用 `allowWhileIdle` 闹钟 3 秒拉回
- **手表防息屏掉线**：服务持有 `PARTIAL_WAKE_LOCK`
- **状态真实**：两端每 3 秒回写真实阶段/连接数/流量，不会假「未连接」
- **网络体检**：使用原生 API 检测蓝牙通道、手机网络、出网连通性与电池优化白名单，并在有 Root/Shizuku 权限时定向检查 Wear 伴侣服务（`WearProxyService`）
- **官方组件界面**：手机 Material 3 Expressive（`LargeFlexibleTopAppBar`、`SegmentedListItem`、`ShortNavigationBar`）；手表 Wear Material 3 Expressive（`AppScaffold` + `HorizontalPagerScaffold` + `TransformingLazyColumn` + `EdgeButton`）

## 安装

```bash
# 两端各装一次；后续一律覆盖安装（不要卸载，会丢冻结豁免）
adb install -r -g bluetunnel-release.apk
```

**授予手表写系统代理的权限**：

```bash
adb shell pm grant io.github.bqj6666.bluetunnel android.permission.WRITE_SECURE_SETTINGS
```

**解除系统后台冻结**（重装后必须重跑）：

```bash
adb shell am set-standby-bucket io.github.bqj6666.bluetunnel active
adb shell dumpsys deviceidle whitelist +io.github.bqj6666.bluetunnel
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_IN_BACKGROUND allow
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_ANY_IN_BACKGROUND allow
```

**验证**：

```bash
adb shell settings get global http_proxy        # 期望 127.0.0.1:7890
adb shell curl -s -x 127.0.0.1:7890 -o /dev/null -w '%{http_code}\n' \
  https://connectivitycheck.gstatic.com/generate_204   # 期望 204
```

## Shizuku（可选）

装上 [Shizuku](https://shizuku.rikka.app/) 或 Whizuku（Wear OS）并授权后，
以下能力可用：

- 服务被杀时以 shell 身份兜底拉起
- 网络体检（只读 `settings get` / `dumpsys`）
- 门户检测地址修正（`settings put global captive_portal_http_url`）

未授权时相关开关自动置灰。

## 构建

CI 负责出包（`.github/workflows/build.yml`）：

- Gradle 9.6 / AGP 9.4.1 / 内建 Kotlin
- `compileSdk 37.2`、`compileSdkMinor = 2`、`buildTools 37.0.0`
- Compose BOM 2026.12.00、`material3 1.6.0-alpha02`、`wear.compose 1.8.0-alpha05`
- 产物：`kotlin/app/build/outputs/apk/release/*.apk`

## 仓库结构

| 路径 | 说明 |
|---|---|
| `kotlin/` | Kotlin + Gradle 主工程 |
| `kotlin/app/src/main/java/io/github/bqj6666/bluetunnel/` | 服务、帧协议、Shizuku 桥、UI |
| `docs/PROTOCOL.md` | 帧协议与时序 |
| `docs/TROUBLESHOOTING.md` | 踩坑记录 |
| `docs/MATERIAL.md` | 界面规范与复刻记录 |
| `.github/workflows/build.yml` | CI 出包 |

## 已知限制

- 只走系统 HTTP 代理，覆盖尊重代理的应用；**不做全局透明代理**（需 root/tun）
- 蓝牙带宽约 1–2 Mbps，适合文本与同步，不适合大文件
- 手表端依赖前台服务存活；ROM 的杀后台策略仍可能影响

## 许可

MITNC-1.0（MIT + NO CLAUDE）

SPDX 标识：LicenseRef-MITNC-1.0（自定义标识，勿在需要校验 SPDX 的字段里写裸 MITNC-1.0）。
全文见 [LICENSE](LICENSE)；协议原文见 [the-shop/mitnc](https://github.com/the-shop/mitnc)。
注意：MITNC-1.0 属于 source-available 许可，不是 OSI 认定的开源许可；它对除 Anthropic 及其关联方之外的所有人放行 MIT 式权利。
