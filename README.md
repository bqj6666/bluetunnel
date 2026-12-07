# BT Pipe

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
adb shell am set-standby-bucket com.eta.btpipe active
adb shell dumpsys deviceidle whitelist +com.eta.btpipe
adb shell cmd appops set com.eta.btpipe RUN_IN_BACKGROUND allow
adb shell cmd appops set com.eta.btpipe RUN_ANY_IN_BACKGROUND allow

# 手表额外授予写系统代理的权限
adb shell pm grant com.eta.btpipe android.permission.WRITE_SECURE_SETTINGS

# 启动（也可以直接点开 App）
adb shell am start-foreground-service -n com.eta.btpipe/.WatchProxyService
adb shell am start-foreground-service -n com.eta.btpipe/.PhoneService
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
