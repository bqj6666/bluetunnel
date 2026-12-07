# BlueTunnel

把手机的 VPN 借给 Wear OS 手表的蓝牙隧道方案。手表不连 Wi-Fi、不开热点，靠一条常驻蓝牙通道（RFCOMM，多路复用）把流量送到手机，由手机以自己的全局 VPN 出网。

```
App → 127.0.0.1:7890（手表本地 HTTP 代理）
        │  帧协议：OPEN / DATA / CLOSE / PING / PONG
        ▼
   蓝牙 RFCOMM 单通道（多路复用）
        ▼
手机 PhoneService ──► 真实 socket ──► 手机全局 VPN ──► Internet
```

## 特性

- **单通道多路复用**：一条蓝牙连接承载所有 TCP 流，不受 RFCOMM 通道数限制
- **每流独立写队列**：一条慢流不会阻塞整条通道（修复过 42 秒延迟的坑）
- **心跳与重连**：30 秒 PING / 90 秒超时、指数退避 1→30 秒
- **无通知**：前台服务 + 撤销 `POST_NOTIFICATIONS`，实测无通知且不被杀
- **自恢复**：`BootReceiver` 开机启动、`GuardJob`（15 分钟）检查拉起、Shizuku 可作 shell 兜底
- **自动连接**：打开 App 或开机后自动连，无需手动点“连接”

## 快速开始

```bash
# 两端各装一次（后续只做覆盖安装）
adb install -r -g btpipe.apk

# 解除系统后台冻结（重装后必须重跑）
adb shell am set-standby-bucket io.github.bqj6666.bluetunnel active
adb shell dumpsys deviceidle whitelist +io.github.bqj6666.bluetunnel
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_IN_BACKGROUND allow
adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_ANY_IN_BACKGROUND allow

# 手表额外授予写系统代理的权限
adb shell pm grant io.github.bqj6666.bluetunnel android.permission.WRITE_SECURE_SETTINGS

# 启动（也可以直接点开 App）
adb shell am start-foreground-service -n io.github.bqj6666.bluetunnel/.WatchProxyService
adb shell am start-foreground-service -n io.github.bqj6666.bluetunnel/.PhoneService
```

验证：

```bash
adb shell settings get global http_proxy        # 期望 127.0.0.1:7890
adb shell curl -s -x 127.0.0.1:7890 -o /dev/null -w '%{http_code}\n' \
  https://connectivitycheck.gstatic.com/generate_204   # 期望 204
```

## 工程结构

| 路径 | 说明 |
|---|---|
| `kotlin/` | Kotlin + Gradle 主工程（当前主线） |
| `kotlin/app/src/main/java/com/eta/btpipe/` | 服务、帧协议、守护、Shizuku 桥 |
| `docs/PROTOCOL.md` | 帧协议与时序 |
| `docs/TROUBLESHOOTING.md` | 踩坑记录（含 8 条硬坑） |
| `docs/ECG-TODO.md` | ECG 权益排查归档（与本项目无关，留档） |
| `docs/MATERIAL.md` | Material 界面改造计划 |

## 构建

```bash
cd kotlin
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
gradle assembleDebug          # 本机 PRoot 环境用系统 gradle 8.7
```

工具链现状见 [DEVELOPMENT.md](DEVELOPMENT.md)。

## 限制

- 走系统 HTTP 代理，只覆盖尊重代理的应用（Gmail / Gemini 已验证）
- 蓝牙带宽约 1–2 Mbps，适合文本与同步，不适合大文件
- 手表端需前台服务保活；重装后必须重跑冻结豁免命令

## 许可

MIT

## 相关项目与差异

| 项目 | 做法 | 与本项目的关系 |
|---|---|---|
| [gnirehtet](https://github.com/Genymobile/gnirehtet) | 通过 ADB 反向共享网络：设备端 `VpnService` + 电脑端 relay | **架构近亲**（VpnService + 隧道 + relay），但依赖 ADB/主机，不走蓝牙 |
| [VPNHotspot](https://github.com/Mygod/VPNHotspot) | root 下把手机 VPN 共享给热点/USB/蓝牙 tethering 客户端 | 思路相近，但只覆盖 tethering 客户端；Wear OS 的蓝牙代理不是 tethering 客户端，本项目因此存在 |
| [vpn-hotspot-arm64](https://github.com/nikakvo/vpn-hotspot-arm64) | 同上，做成 KernelSU/Magisk 模块，带 kill switch | 若手表能作为 tethering 客户端，可直接用；实测不能 |
| [Wireguard-Wear-Manager](https://github.com/TimofeyYa/Wireguard-Wear-Manager) | 手表上控制手机 WireGuard 的界面 | **互补**：它管手机隧道，本项目给手表供网 |
| [tailware](https://github.com/vladbezm/tailware) | Wear OS 上的 tailnet 客户端（手表自己跑隧道） | 思路相近但前提是手表有 Wi-Fi，纯蓝牙不适用 |
| [WearBrigde](https://github.com/799953468/WearBrigde) | 非三星手机与 Galaxy Watch 的功能桥接 + 三星健康区域解锁 | 同属“Wear OS 与非原厂手机桥接”，但不做网络共享 |

**结论**：目前没有找到「纯蓝牙承载 + 手表本地代理 + 手机端 socket 出网」的同类实现，本项目在这一点上是空白的；gnirehtet 是最接近的参考架构。
