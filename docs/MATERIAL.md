# Material 界面改造计划

## 现状

`MainActivity` 是最小实现：一个 `TextView` + 两个 `Button`，用代码拼 `LinearLayout`，无主题、无 Compose。

## 目标

- Wear OS 上用 **Compose for Wear OS**（`androidx.wear.compose`）而非手机版 Material3
- 手机端用 **Material3**（已完成依赖接入：`compose-bom` + `material3`）
- 两端共用状态模型，界面只是壳

## 建议的信息架构

手表（Wear Compose）：

1. **状态页**：连接中 / 已连接 / 通道异常 / 代理未设置，一屏大字 + 颜色
2. **操作**：启动、停止、重启通道、请求 Shizuku 权限
3. **统计**：当前活跃流数、今日流量、最近一次握手耗时

手机（Material3）：

1. 顶部：服务开关 + 连接状态
2. 卡片：蓝牙设备、系统代理状态、Shizuku 状态
3. 列表：实时流（域名、字节数、耗时），可点开看错误

## 依赖

```kotlin
// 手表
implementation("androidx.wear.compose:compose-material3:1.0.0-alpha26")
implementation("androidx.wear.compose:compose-foundation:1.4.0")
// 手机（已加）
implementation(platform("androidx.compose:compose-bom:2024.09.03"))
implementation("androidx.compose.material3:material3")
```

## 实现顺序

1. 抽出 `TunnelState`（单例 `StateFlow`）：连接状态、活跃流、错误、耗时
2. 服务向 `TunnelState` 上报，界面只订阅
3. 手表先做状态页（只读），再补操作按钮
4. 手机端用 Material3 重构，加“一键解冻”提示（引导执行四条 adb 命令）

## 注意

- Wear OS 的 Compose 与手机版 Material3 不能混用，需按设备分支
- 界面不承担保活职责，服务仍独立前台运行

## 当前落地状态（v2.2）

已实现双 UI 骨架：

| 位置 | 文件 | 说明 |
|---|---|---|
| 状态层 | `ui/TunnelState.kt` | 单例 `StateFlow`：阶段、活跃流、代理地址、Shizuku 状态、最近握手耗时 |
| 手机 | `ui/phone/PhoneScreen.kt` | Material3：`Scaffold` + `TopAppBar` + 两张 `Card` + 操作按钮 |
| 手表 | `ui/wear/WearScreen.kt` | 圆屏单列大字号布局（Material3 基础组件），Wear Compose 到位后替换 |
| 入口 | `MainActivity.kt` | 按 `android.hardware.type.watch` 分流到两套 UI |

## 升级到 M3 Expressive / Wear Expressive 的阻塞点

- 需要 `androidx.compose.material3:1.6.0-alpha02`、`androidx.wear.compose:compose-material3:1.8.0-alpha05`、`compose-bom:2026.12.00`
- 本机 Gradle 走阿里云镜像，**缺 `compose.animation:1.14.0-alpha02`**，依赖解析失败；`dl.google.com` 被 init 脚本屏蔽
- 需要：可直连 Google Maven 的网络 + compileSdk 36（platform-36 已下载）+ AGP ≥ 8.9

满足条件后，改动仅三处：替换 BOM 与 material3 版本、`MaterialTheme` 换成 `MaterialExpressiveTheme`、手表换成 Wear `Scaffold`。

## v3.1 图标与界面

- 图标改为**白底**自适应图标：前景几何蓝牙符文 + 同心隧道环，`monochrome` 单色层支持 Material You 主题着色
- 手机界面按 M3 结构重排：`TopAppBar` + 状态卡（圆点指示 + headline）+ 信息卡 + `Button`/`OutlinedButton`/`FilledTonalButton`
- 颜色取自 `MaterialTheme.colorScheme`（`surfaceContainerLowest` / `primary` / `tertiary` / `error`），不写死颜色

## 仍待解决：Expressive 依赖

实测 `material3:1.6.0-alpha02` 可解析，但 `compose.animation:animation-graphics-android:1.14.0-alpha02` 在阿里云镜像只同步了 `.pom`、缺 `.aar`，Gradle 回退到 `.jar` 后判定失败；init 脚本又屏蔽了 `dl.google.com`。

可行方案（任选一）：

1. 放行 `dl.google.com`（删除 `~/.gradle/init.d/aliyun-mirror.gradle` 或用能直连的网络）
2. 换用带完整 AAR 的镜像源
3. 在能直连的机器上构建后把 AAR 缓存拷回来

## 方案 1 实测结果（放行 dl.google.com）

- 删除 `~/.gradle/init.d/aliyun-mirror.gradle` 后，Gradle 可直连 Google Maven，**依赖能下载**
- 但 Expressive 依赖链要求更高的构建工具：
 - `androidx.compose.ui:ui-android:1.14.0-alpha02` → 需要 **AGP ≥ 9.4.0**
 - `androidx.compose.material3:1.5.0` / `wear.compose:1.7.2` → 需要 **AGP ≥ 9.1.0 + compileSdk 37**
- AGP 9.x 要求 **Gradle 9.x**，而 Gradle 9.6 在本机 PRoot 环境启动即报 `Mount point not found`

结论：**在能跑 Gradle 9 的机器上（或 x86_64 开发机）才能启用 Expressive**；本机只能停留在 Material 3 稳定版（1.3.x）的组件风格。
