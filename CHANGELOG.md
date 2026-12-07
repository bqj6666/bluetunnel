# CHANGELOG

## v3.0

- 包名改为 `io.github.bqj6666.bluetunnel`，应用更名 **BlueTunnel（蓝隧）**
- 新增自绘自适应图标（矢量前景 + 单色层，支持 Material You 主题）
- 双 UI：手机 Material3、手表圆屏布局，状态层 `TunnelState`
- 兼容 Shizuku 授权与 shell 兜底


## v2.0（未发版，Kotlin 重写）

- 全量迁移到 Kotlin + Gradle 工程（`kotlin/`）
- 接入 Shizuku（api/provider 13.1.5），`GuardJob` 可用 shell 兜底拉起服务
- 修复：`accept` 后立即关闭监听会断开已建连接
- 修复：手机端同步写目标 socket 阻塞整条通道 → 每流独立写队列 + 写线程
- 修复：`OPEN` 等待无超时 → 10 秒超时回 502
- 调整：`accept(timeout)` 15 秒 → 5 分钟，减少 SDP 反复重建
- 新增：`BootReceiver` + `GuardJob` 自恢复
- 文档：README / ARCHITECTURE / DEVELOPMENT / MATERIAL 计划

## v1.8（Java 版最后一个可用版本）

- 去掉失败的手工 Shizuku 集成（缺 `moe.shizuku.server.*` 桩类）
- JobScheduler 保活与开机自启
- 签名统一，支持覆盖安装

## v1.5

- 恢复 `startForeground`：此前移除导致服务被系统 5 秒内回收，表现为“突然断网”
- 通知通过撤销 `POST_NOTIFICATIONS` 隐藏

## v1.4

- 重连改指数退避（1→30 秒），去掉连接风暴
- 去掉手机端监听重建看门狗（会打断正常连接）

## v1.2 / v1.3

- 通道心跳 PING/PONG 与断线重连
- 服务退出时清除系统代理，避免假死断网

## v1.0

- 首个可用版本：单通道多路复用 + 本地 HTTP 代理 + 手机端转发
