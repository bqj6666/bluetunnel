# BT Pipe

把手机的 VPN 借给 Wear OS 手表的蓝牙隧道方案。手表不连 Wi-Fi、不开热点，靠一条常驻蓝牙通道（RFCOMM，多路复用）把流量送到手机，由手机以自己的全局 VPN 出网。

## 为什么做这个

- Wear OS 的蓝牙代理只支持受限请求（例如 Play 商店），Gemini、Gmail 这类需要真实连接的场景跑不起来
- AOSP 的 `enableWearTethering` 在当前 Tethering 模块里是空实现，手表拿不到 IP
- 手机开热点虽然能用，但耗电高

本方案：手表端跑一个本地 HTTP 代理，所有请求经蓝牙隧道交给手机；手机端直接开 socket，天然吃手机的 VPN。

## 架构

```
App → 127.0.0.1:7890 (手表本地代理)
        │  帧协议（OPEN/DATA/CLOSE，多路复用）
        ▼
   蓝牙 RFCOMM 单通道
        ▼
手机 PhoneService ──► 真实 socket ──► 手机全局 VPN ──► Internet
```

协议细节见 [docs/PROTOCOL.md](docs/PROTOCOL.md)。

## 组成

| 模块 | 作用 |
|---|---|
| `WatchProxyService` | 手表端：本地 HTTP 代理 + 蓝牙客户端 + 单通道多路复用；开机自动启动、自动写系统代理（需 `WRITE_SECURE_SETTINGS`） |
| `PhoneService` | 手机端：蓝牙服务端，按帧把每条流 dial 出去并双向转发 |
| `BootReceiver` | 开机自启对应模式的服务 |
| `MainActivity` | 手动启动入口（可选，平时不用打开） |

## 要求

- 两端均需 Android 11+（`minSdk 30`），手表为 Wear OS
- 手表需授予 `WRITE_SECURE_SETTINGS`（否则需手动设置系统代理）
- 手表与手机已蓝牙配对
- 手表端建议常驻前台服务，避免被系统回收

## 安装

```bash
# 手机
adb install -r -g btpipe.apk
# 手机端服务（也可直接打开 App 一次）
adb shell am start-foreground-service -n com.eta.btpipe/.PhoneService

# 手表
adb install -r -g btpipe.apk
adb shell pm grant com.eta.btpipe android.permission.WRITE_SECURE_SETTINGS
adb shell am start-foreground-service -n com.eta.btpipe/.WatchProxyService
```

验证：

```bash
adb shell settings get global http_proxy        # 期望 127.0.0.1:7890
adb logcat -s BTPipe                            # 期望「蓝牙通道已建立」「已回 200」
```

## 构建

不依赖 Gradle，脚本直接调用 SDK 的 `aapt2` / `javac` / `d8` / `zipalign` / `apksigner`：

```bash
SDK=/path/to/android-sdk BUILD_TOOLS=35.0.0 PLATFORM=android-35 ./build.sh
```

详见 `build.sh` 顶部注释。

## 已知限制

- 走的是系统 HTTP 代理，只覆盖尊重代理的应用；已验证 Gmail、Gemini 可用
- 逐条流在手机端开真实 socket，蓝牙带宽约 1–2 Mbps
- 手表端需要常驻前台服务

## 路线图

- [ ] VpnService 模式，覆盖不读系统代理的应用
- [ ] 单通道内做流量控制，避免大文件下载阻塞交互请求
- [ ] 更细的域名/IP 分流规则

## 许可

Apache-2.0，见 [LICENSE](LICENSE)。

## 无通知部署（推荐）

结论先行：**必须调用 startForeground，再撤销通知权限来隐藏通知**。这是实测在 Wear OS 上唯一「没有通知、又不会被杀」的组合。

```bash
# 1) 撤销通知权限（前台服务通知即不再显示）
adb shell pm revoke com.eta.btpipe android.permission.POST_NOTIFICATIONS

# 2) 用前台服务启动（必须，否则手表会立即回收进程）
adb shell am start-foreground-service -n com.eta.btpipe/.WatchProxyService
adb shell am start-foreground-service -n com.eta.btpipe/.PhoneService

# 3) 电池白名单，减少被杀
adb shell dumpsys deviceidle whitelist +com.eta.btpipe
```

注意：曾尝试完全不用前台服务（只 `am start-service` / 以 `start-foreground-service` 启动却不调 `startForeground`），两者都会导致进程在数秒内被系统回收：服务记录在、代理端口不监听、系统代理残留，表现为「突然断网」。v1.5 起恢复无条件 `startForeground`，通知靠撤销 POST_NOTIFICATIONS 隐藏。

## Shizuku 守护

前台服务偶发被杀时，用 Shizuku 的 shell 权限定期检查并拉起：

```sh
while true; do
  pidof com.eta.btpipe >/dev/null 2>&1 || \
    am start-foreground-service -n com.eta.btpipe/.WatchProxyService
  sleep 60
done
```

手机端同理，目标换成 `.PhoneService`。

## 自愈机制（v1.3）

- 手表端：30s 心跳 PING/PONG，90s 无响应才断开重连；通道为空时代理立即返回 502，不再挂死
- 手表端重连采用指数退避（1→2→4→8→16→30 秒封顶），避免连接风暴打满蓝牙栈
- 手机端不做监听重建（实测频繁重建会打断正常连接），仅把 accept 异常捕获升级为 Throwable
- 两端退出时清除系统代理，避免"代理没了但设置还在"导致整机断网

## 保活（v1.6+）

- `BootReceiver` 开机拉起前台服务，并注册 `GuardJob`
- `GuardJob`（JobScheduler，15 分钟一次，`setPersisted`）发现服务不在就重新拉起
- 服务内 `RUNNING` 静态标记用于判断存活

> 尝试过接入 Shizuku API（`dev.rikka.shizuku:api` + `provider`）以 shell 身份兜底拉起，但手工构建（无 Gradle/AIDL）缺少 `moe.shizuku.server.*` 桩类，启动即 `ClassNotFoundException`，已回退，不建议在无 Gradle 的构建方式下接 Shizuku。

## Kotlin/Gradle 版（v2.0）

源码在 `kotlin/`，构建：

```bash
cd kotlin && ./gradlew assembleDebug    # 或 gradle assembleDebug
```

### 升级方式（重要）

**只做覆盖安装，不要卸载重装**：

```bash
adb install -r -g app-debug.apk
```

- 卸载会重置系统的后台冻结豁免（standby bucket / deviceidle 白名单 / appops），必须重跑：

```bash
adb shell am set-standby-bucket com.eta.btpipe active
adb shell dumpsys deviceidle whitelist +com.eta.btpipe
adb shell cmd appops set com.eta.btpipe RUN_IN_BACKGROUND allow
adb shell cmd appops set com.eta.btpipe RUN_ANY_IN_BACKGROUND allow
```

- 覆盖安装要求签名一致，请固定使用同一 keystore；换签名会触发 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`，只能卸载，等于丢掉豁免
