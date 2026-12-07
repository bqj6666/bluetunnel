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
